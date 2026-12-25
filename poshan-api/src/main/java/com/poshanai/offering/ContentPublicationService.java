package com.poshanai.offering;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.offering.internal.ClaimCheck;
import com.poshanai.offering.internal.Meal;
import com.poshanai.offering.internal.MealRepository;
import com.poshanai.offering.internal.OfferedRecipe;
import com.poshanai.offering.internal.OfferedRecipeRepository;
import com.poshanai.offering.internal.PlanRepository;
import com.poshanai.offering.internal.PlanVersion;
import com.poshanai.offering.internal.PlanVersionRepository;
import com.poshanai.offering.internal.RecipeAnalyser;
import com.poshanai.offering.internal.RecipePublicationRules;
import com.poshanai.offering.internal.RecipeVersion;
import com.poshanai.offering.internal.RecipeVersionRepository;
import com.poshanai.offering.internal.Reference;
import com.poshanai.offering.internal.ReferenceRepository;
import com.poshanai.offering.internal.ReviewState;
import com.poshanai.partner.NutritionistDirectoryService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.servicearea.CoverageService;
import com.poshanai.servicearea.WeekClock;
import java.time.Clock;
import java.time.DayOfWeek;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The way of recipes, plans and references from draft to customer: submitted, reviewed by somebody else, published. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class ContentPublicationService {

    private static final int REVIEW_WORKING_DAYS = 3;

    private final RecipeVersionRepository recipeVersionRepository;
    private final OfferedRecipeRepository offeredRecipeRepository;
    private final PlanVersionRepository planVersionRepository;
    private final PlanRepository planRepository;
    private final ReferenceRepository referenceRepository;
    private final MealRepository mealRepository;
    private final RecipeAnalyser recipeAnalyser;
    private final PlanService planService;
    private final AuthorAccessService authorAccessService;
    private final StaffAccessService staffAccessService;
    private final NutritionistDirectoryService nutritionistDirectoryService;
    private final CoverageService coverageService;
    private final WeekClock weekClock;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;

    /** The three kinds of content seen as one thing with a state. */
    private record Item(
            ContentKind kind, UUID id, UUID organisationId, String title, String text, ReviewState review) {}

    @Transactional
    public void submit(AccountView caller, ContentKind kind, UUID id) {
        Item item = find(kind, id);
        authorAccessService.requireApprovedAuthor(caller, item.organisationId());
        requireNoProblems(item);
        item.review().submit(caller.id(), clock.instant());
        record(caller, item);
    }

    @Transactional
    public void takeBack(AccountView caller, ContentKind kind, UUID id) {
        Item item = find(kind, id);
        authorAccessService.requireAuthor(caller, item.organisationId());
        if (item.review().getStatus() == ContentStatus.CHANGES_REQUESTED) {
            return;
        }
        item.review().backToDraft();
        record(caller, item);
    }

    @Transactional(readOnly = true)
    public List<ReviewItemView> queue(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.CONTENT_REVIEW);
        List<Item> items = new ArrayList<>();
        recipeVersionRepository.findWithStatus(ContentStatus.SUBMITTED).forEach(recipe -> items.add(item(recipe)));
        planVersionRepository.findWithStatus(ContentStatus.SUBMITTED).forEach(plan -> items.add(item(plan)));
        referenceRepository.findWithStatus(ContentStatus.SUBMITTED).forEach(reference -> items.add(item(reference)));
        return items.stream()
                .sorted(Comparator.comparing(item -> item.review().getSubmittedAt()))
                .map(item -> new ReviewItemView(
                        item.kind(),
                        item.id(),
                        item.title(),
                        nutritionistDirectoryService.of(item.organisationId()),
                        item.review().getSubmittedAt(),
                        isOverdue(item.review().getSubmittedAt())))
                .toList();
    }

    @Transactional
    public void review(
            AccountView caller, ContentKind kind, UUID id, ReviewChecklist checklist, boolean approve, String reason) {
        Item item = find(kind, id);
        authorAccessService.requireReviewer(caller, item.organisationId());
        if (!approve && (reason == null || reason.isBlank())) {
            throw new InvalidInputException("Say what has to change.");
        }
        if (approve) {
            if (!checklist.allPassed()) {
                throw new BusinessRuleViolationException("Every point of the checklist has to be fine for approval.");
            }
            List<String> claims = ClaimCheck.claimsIn(item.text());
            if (!claims.isEmpty()) {
                throw new BusinessRuleViolationException("The text makes a health claim and has to be changed first: "
                        + String.join(", ", claims) + ".");
            }
            requireNoProblems(item);
        }
        String cleanReason = reason == null ? null : reason.strip();
        item.review().review(approve, cleanReason, caller.id(), clock.instant());
        record(caller, item);
        applicationEventPublisher.publishEvent(
                new ContentReviewed(Ids.newId(), item.organisationId(), kind, item.title(), approve, cleanReason));
    }

    /** @param firstWeek for a plan only: the Monday from which it is served */
    @Transactional
    public void publish(AccountView caller, ContentKind kind, UUID id, LocalDate firstWeek) {
        Item item = find(kind, id);
        authorAccessService.requireApprovedAuthor(caller, item.organisationId());
        requireNoProblems(item);
        switch (kind) {
            case RECIPE -> publishRecipe(id);
            case PLAN -> publishPlan(id, firstWeek);
            case REFERENCE -> item.review().publish(clock.instant());
        }
        record(caller, item);
    }

    /** Stops new use. Weeks that are locked already go ahead unchanged. */
    @Transactional
    public void withdraw(AccountView caller, ContentKind kind, UUID id, String reason) {
        Item item = find(kind, id);
        if (!staffAccessService.permissionsOf(caller.id()).contains(StaffPermission.CONTENT_REVIEW)) {
            authorAccessService.requireAuthor(caller, item.organisationId());
        }
        item.review().withdraw(reason.strip());
        recordWithdrawal(caller, item, reason, false);
    }

    /** Stops everything from this recipe at once, in every version and also in locked weeks (BR-26). */
    @Transactional
    public void blockForSafety(AccountView caller, UUID recipeVersionId, String reason) {
        staffAccessService.require(caller, StaffPermission.RECALL);
        Item item = find(ContentKind.RECIPE, recipeVersionId);
        UUID recipeId =
                recipeVersionRepository.findById(recipeVersionId).orElseThrow().getRecipeId();
        OfferedRecipe recipe =
                offeredRecipeRepository.findByIdForUpdate(recipeId).orElseThrow();
        if (recipe.getSafetyBlockedAt() != null) {
            throw new BusinessRuleViolationException("This recipe is already blocked.");
        }
        recipe.blockForSafety(clock.instant());
        recipeVersionRepository.findByRecipeIdOrderByVersionNoDesc(recipeId).stream()
                .filter(version -> version.getReview().getStatus().isReleased())
                .forEach(version -> version.getReview().withdraw(reason.strip()));
        recordWithdrawal(caller, item, reason, true);
        applicationEventPublisher.publishEvent(new RecipeBlocked(Ids.newId(), recipeId, item.title(), reason.strip()));
    }

    @Transactional(readOnly = true)
    public WithdrawalImpact impact(AccountView caller, UUID recipeVersionId) {
        Item item = find(ContentKind.RECIPE, recipeVersionId);
        authorAccessService.requireAuthorOrReviewer(
                caller, item.organisationId(), item.review().getStatus());
        UUID recipeId =
                recipeVersionRepository.findById(recipeVersionId).orElseThrow().getRecipeId();
        List<UUID> meals = mealRepository.findByRecipeId(recipeId).stream()
                .map(Meal::getId)
                .toList();
        return new WithdrawalImpact(
                meals.isEmpty()
                        ? List.of()
                        : planVersionRepository.findReleasedWithMeals(meals).stream()
                                .map(PlanVersion::getName)
                                .distinct()
                                .sorted()
                                .toList());
    }

    /** Published recipes whose ingredients were corrected after the review, so somebody should look again. */
    @Transactional(readOnly = true)
    public List<ReviewItemView> changedSinceReview(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.CONTENT_REVIEW);
        return recipeVersionRepository.findWithStatus(ContentStatus.PUBLISHED).stream()
                .filter(recipe -> recipeAnalyser
                        .analyse(recipe)
                        .ingredientsChangedAt()
                        .isAfter(recipe.getReview().getReviewedAt()))
                .map(recipe -> new ReviewItemView(
                        ContentKind.RECIPE,
                        recipe.getId(),
                        recipe.getName(),
                        nutritionistDirectoryService.of(recipe.getOrganisationId()),
                        recipe.getReview().getSubmittedAt(),
                        false))
                .toList();
    }

    private void publishRecipe(UUID versionId) {
        RecipeVersion version = recipeVersionRepository.findById(versionId).orElseThrow();
        offeredRecipeRepository.findByIdForUpdate(version.getRecipeId()).orElseThrow();
        recipeVersionRepository.findPublished(version.getRecipeId()).ifPresent(earlier -> {
            earlier.getReview().supersede();
            // Written before the new version is published: the database allows only one published version.
            recipeVersionRepository.saveAndFlush(earlier);
        });
        version.getReview().publish(clock.instant());
    }

    private void publishPlan(UUID versionId, LocalDate firstWeek) {
        PlanVersion version = planVersionRepository.findById(versionId).orElseThrow();
        planRepository.findByIdForUpdate(version.getPlanId()).orElseThrow();
        if (firstWeek == null || firstWeek.getDayOfWeek() != DayOfWeek.MONDAY) {
            throw new InvalidInputException("Choose the Monday from which the plan is served.");
        }
        LocalDate earliest = coverageService.areasForPartners().stream()
                .map(area -> weekClock.firstOpenWeek(area.id()))
                .max(Comparator.naturalOrder())
                .orElseThrow(() -> new BusinessRuleViolationException("There is no service area yet."));
        if (firstWeek.isBefore(earliest)) {
            throw new BusinessRuleViolationException("The first week can be " + earliest + " or later.");
        }
        planVersionRepository.findPublished(version.getPlanId()).ifPresent(earlier -> {
            earlier.getReview().supersede();
            planVersionRepository.saveAndFlush(earlier);
        });
        version.publishFrom(firstWeek, clock.instant());
        applicationEventPublisher.publishEvent(
                new PlanPublished(Ids.newId(), version.getPlanId(), versionId, version.getName(), firstWeek));
    }

    private void requireNoProblems(Item item) {
        List<String> problems = switch (item.kind()) {
            case RECIPE -> {
                RecipeVersion recipe =
                        recipeVersionRepository.findById(item.id()).orElseThrow();
                yield RecipePublicationRules.problems(recipe, recipeAnalyser.analyse(recipe), LocalDate.now(clock));
            }
            case PLAN ->
                planService.problems(planVersionRepository.findById(item.id()).orElseThrow());
            case REFERENCE -> List.of();
        };
        if (!problems.isEmpty()) {
            throw new BusinessRuleViolationException(String.join("; ", problems) + ".");
        }
    }

    private Item find(ContentKind kind, UUID id) {
        return switch (kind) {
            case RECIPE ->
                recipeVersionRepository
                        .findById(id)
                        .map(ContentPublicationService::item)
                        .orElseThrow(() -> new ResourceNotFoundException("This recipe does not exist."));
            case PLAN ->
                planVersionRepository
                        .findById(id)
                        .map(ContentPublicationService::item)
                        .orElseThrow(() -> new ResourceNotFoundException("This plan does not exist."));
            case REFERENCE ->
                referenceRepository
                        .findById(id)
                        .map(ContentPublicationService::item)
                        .orElseThrow(() -> new ResourceNotFoundException("This reference does not exist."));
        };
    }

    private static Item item(RecipeVersion recipe) {
        return new Item(
                ContentKind.RECIPE,
                recipe.getId(),
                recipe.getOrganisationId(),
                recipe.getName(),
                recipe.allText(),
                recipe.getReview());
    }

    private static Item item(PlanVersion plan) {
        return new Item(
                ContentKind.PLAN,
                plan.getId(),
                plan.getOrganisationId(),
                plan.getName(),
                plan.allText(),
                plan.getReview());
    }

    private static Item item(Reference reference) {
        return new Item(
                ContentKind.REFERENCE,
                reference.getId(),
                reference.getOrganisationId(),
                reference.getTitle(),
                reference.getTitle() + "\n" + reference.getDescription(),
                reference.getReview());
    }

    private boolean isOverdue(Instant submittedAt) {
        LocalDate day = LocalDate.ofInstant(submittedAt, ZoneOffset.UTC);
        LocalDate today = LocalDate.now(clock);
        int workingDays = 0;
        while (day.isBefore(today)) {
            day = day.plusDays(1);
            if (day.getDayOfWeek() != DayOfWeek.SATURDAY && day.getDayOfWeek() != DayOfWeek.SUNDAY) {
                workingDays++;
            }
        }
        return workingDays > REVIEW_WORKING_DAYS;
    }

    private void record(AccountView caller, Item item) {
        auditService.recordForOrganisation(
                AuditAction.CONTENT_STATUS_CHANGED,
                caller.id(),
                item.organisationId(),
                item.kind().name().toLowerCase(Locale.ROOT),
                item.id(),
                Map.of("to", item.review().getStatus().name()));
    }

    private void recordWithdrawal(AccountView caller, Item item, String reason, boolean safety) {
        auditService.recordForOrganisation(
                AuditAction.CONTENT_WITHDRAWN,
                caller.id(),
                item.organisationId(),
                item.kind().name().toLowerCase(Locale.ROOT),
                item.id(),
                Map.of("reason", reason.strip(), "safety", String.valueOf(safety)));
    }
}
