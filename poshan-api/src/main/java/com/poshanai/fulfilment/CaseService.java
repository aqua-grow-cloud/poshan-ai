package com.poshanai.fulfilment;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.IngredientFacts;
import com.poshanai.catalogue.IngredientFactsService;
import com.poshanai.fulfilment.internal.Allocator;
import com.poshanai.fulfilment.internal.Batch;
import com.poshanai.fulfilment.internal.BatchMeal;
import com.poshanai.fulfilment.internal.BatchMealRepository;
import com.poshanai.fulfilment.internal.BatchRepository;
import com.poshanai.fulfilment.internal.BatchSheets;
import com.poshanai.fulfilment.internal.CaseOutcomes;
import com.poshanai.fulfilment.internal.KitchenLoads;
import com.poshanai.fulfilment.internal.SubstituteCheck;
import com.poshanai.fulfilment.internal.Withdrawals;
import com.poshanai.fulfilment.internal.WorkCase;
import com.poshanai.fulfilment.internal.WorkCaseRepository;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.identity.UserAccountService;
import com.poshanai.ordering.ConfirmedMeal;
import com.poshanai.ordering.MealProgressService;
import com.poshanai.ordering.MealReason;
import com.poshanai.ordering.MealStatus;
import com.poshanai.ordering.ProblemPhoto;
import com.poshanai.partner.PartnerEligibilityService;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.Ids;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.servicearea.CoverageService;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** The operator's queue: everything that threatens a confirmed meal, sorted by the time that is left. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class CaseService {

    private final WorkCaseRepository workCaseRepository;
    private final CaseOutcomes caseOutcomes;
    private final BatchRepository batchRepository;
    private final BatchMealRepository batchMealRepository;
    private final Allocator allocator;
    private final KitchenLoads kitchenLoads;
    private final Withdrawals withdrawals;
    private final SubstituteCheck substituteCheck;
    private final BatchSheets batchSheets;
    private final IngredientFactsService ingredientFactsService;
    private final MealProgressService mealProgressService;
    private final PartnerEligibilityService partnerEligibilityService;
    private final StaffAccessService staffAccessService;
    private final UserAccountService userAccountService;
    private final AuditService auditService;
    private final ApplicationEventPublisher applicationEventPublisher;
    private final Clock clock;
    private final CoverageService coverageService;

    @Transactional(readOnly = true)
    public List<CaseView> open(AccountView caller) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        return workCaseRepository.findByClosedAtIsNullOrderByDeadline().stream()
                .map(this::summary)
                .toList();
    }

    @Transactional(readOnly = true)
    public CaseDetailView detail(AccountView caller, UUID caseId) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        return detail(workCaseRepository.findById(caseId).orElseThrow(CaseService::unknown));
    }

    /** Who could cook the meals of this case that have no outcome yet. */
    @Transactional(readOnly = true)
    public List<KitchenOption> kitchens(AccountView caller, UUID caseId) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        WorkCase workCase = workCaseRepository.findById(caseId).orElseThrow(CaseService::unknown);
        return allocator.options(caseOutcomes.unsettled(workCase), workCase.getAreaId());
    }

    @Transactional(readOnly = true)
    public ProblemPhoto photo(AccountView caller, UUID caseId) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        WorkCase workCase = workCaseRepository.findById(caseId).orElseThrow(CaseService::unknown);
        if (workCase.getPhoto() == null) {
            throw new ResourceNotFoundException("There is no photo.");
        }
        return new ProblemPhoto(workCase.getPhotoType(), workCase.getPhoto());
    }

    @Transactional
    public CaseDetailView take(AccountView caller, UUID caseId) {
        WorkCase workCase = locked(caller, caseId);
        workCase.take(caller.id());
        audit(AuditAction.CASE_TAKEN, caller, caseId, Map.of());
        return detail(workCase);
    }

    /** The kitchen can cook after all. */
    @Transactional
    public CaseDetailView goOn(AccountView caller, UUID caseId) {
        WorkCase workCase = locked(caller, caseId);
        for (Batch batch : held(workCase)) {
            if (!partnerEligibilityService.kitchenMayWork(batch.getKitchenId(), batch.getProductionDate())) {
                throw new BusinessRuleViolationException("This kitchen may not work at the moment.");
            }
            batch.release();
        }
        audit(AuditAction.CASE_DECIDED, caller, caseId, Map.of("decision", "GO_ON"));
        return detail(workCase);
    }

    /** @param kitchenId the kitchen to ask, or null to let the system look for one */
    @Transactional
    public CaseDetailView reassign(AccountView caller, UUID caseId, UUID kitchenId, String reason) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        UUID areaId = workCaseRepository
                .findById(caseId)
                .orElseThrow(CaseService::unknown)
                .getAreaId();
        kitchenLoads.lockArea(areaId);
        WorkCase workCase = locked(caller, caseId);
        for (Batch batch : held(workCase)) {
            if (batch.getStatus() != BatchStatus.ACCEPTED) {
                throw new BusinessRuleViolationException(
                        "Cooking has started, so this work cannot move to another kitchen any more.");
            }
            withdrawals.release(batch, BatchStatus.CANCELLED, "Reassigned: " + reason.strip(), caller.id());
        }
        if (kitchenId != null) {
            Set<UUID> placed =
                    batchMealRepository.findByCustomerMealIdInAndActiveTrue(workCase.getCustomerMealIds()).stream()
                            .map(BatchMeal::getCustomerMealId)
                            .collect(Collectors.toSet());
            List<ConfirmedMeal> waiting = caseOutcomes.unsettled(workCase).stream()
                    .filter(meal -> meal.status() == MealStatus.SCHEDULED && !placed.contains(meal.id()))
                    .toList();
            if (waiting.isEmpty()) {
                throw new BusinessRuleViolationException("No meal of this case is waiting for a kitchen.");
            }
            allocator.assign(waiting, areaId, kitchenId, reason.strip(), true);
        }
        audit(AuditAction.CASE_DECIDED, caller, caseId, Map.of("decision", "REASSIGN"));
        return detail(workCase);
    }

    /** Allows the suggested ingredient. Customers who must not get it are left out and refunded. */
    @Transactional
    public CaseDetailView approveSubstitute(AccountView caller, UUID caseId) {
        WorkCase workCase = locked(caller, caseId);
        if (workCase.getSubstituteId() == null) {
            throw new BusinessRuleViolationException("The kitchen did not suggest a replacement.");
        }
        Map<UUID, IngredientFacts> facts =
                ingredientFactsService.of(List.of(workCase.getReplaceId(), workCase.getSubstituteId()));
        IngredientFacts substitute = facts.get(workCase.getSubstituteId());
        String market = coverageService.marketOf(workCase.getAreaId());
        for (Batch batch : held(workCase)) {
            Map<Boolean, List<BatchMeal>> byConflict = mealsOf(batch).stream()
                    .collect(Collectors.partitioningBy(meal -> substituteCheck
                            .conflict(meal.getUserId(), substitute, market)
                            .isPresent()));
            batch.release();
            withdrawals.giveUp(
                    byConflict.get(true).stream()
                            .map(BatchMeal::getCustomerMealId)
                            .toList(),
                    MealReason.KITCHEN_FAILED);
            if (byConflict.get(false).isEmpty()) {
                continue;
            }
            batch.substitute(workCase.getReplaceId(), workCase.getSubstituteId());
            byConflict.get(false).stream()
                    .map(BatchMeal::getUserId)
                    .distinct()
                    .forEach(userId -> applicationEventPublisher.publishEvent(new IngredientReplaced(
                            Ids.newId(),
                            userId,
                            batch.getName(),
                            batch.getServiceDate(),
                            facts.get(workCase.getReplaceId()).name(),
                            substitute.name())));
        }
        audit(AuditAction.CASE_DECIDED, caller, caseId, Map.of("decision", "SUBSTITUTE"));
        return detail(workCase);
    }

    /** Cancels every meal of the case that has no outcome yet, with a refund in the same step. */
    @Transactional
    public CaseDetailView giveUp(AccountView caller, UUID caseId) {
        WorkCase workCase = locked(caller, caseId);
        MealReason reason = switch (workCase.getKind()) {
            case NO_KITCHEN -> MealReason.NO_KITCHEN;
            case KITCHEN_PROBLEM, KITCHEN_NOT_ALLOWED -> MealReason.KITCHEN_FAILED;
            case NO_COURIER, PICKUP_LATE -> MealReason.NO_COURIER;
            case BOX_MISSING, COURIER_BREAKDOWN, DELIVERY_LATE -> MealReason.DELIVERY_FAILED;
        };
        withdrawals.giveUp(
                caseOutcomes.unsettled(workCase).stream().map(ConfirmedMeal::id).toList(), reason);
        audit(AuditAction.CASE_DECIDED, caller, caseId, Map.of("decision", "GIVE_UP"));
        return detail(workCase);
    }

    /** Refused while any affected meal has no outcome. */
    @Transactional
    public void close(AccountView caller, UUID caseId, String outcome, String reason) {
        WorkCase workCase = locked(caller, caseId);
        int unsettled = caseOutcomes.unsettled(workCase).size();
        if (unsettled > 0) {
            throw new BusinessRuleViolationException(unsettled + " meals of this case have no outcome yet.");
        }
        workCase.close(outcome.strip(), reason.strip(), caller.id(), clock.instant());
        audit(AuditAction.CASE_CLOSED, caller, caseId, Map.of("outcome", outcome.strip()));
    }

    private List<Batch> held(WorkCase workCase) {
        return batchRepository.findAllForUpdate(batchRepository.findByHeldBy(workCase.getId()).stream()
                .map(Batch::getId)
                .toList());
    }

    private List<BatchMeal> mealsOf(Batch batch) {
        return batchMealRepository.findByBatchIdInAndActiveTrueOrderByCustomerMealId(List.of(batch.getId()));
    }

    private WorkCase locked(AccountView caller, UUID caseId) {
        staffAccessService.require(caller, StaffPermission.OPERATIONS);
        WorkCase workCase = workCaseRepository.findByIdForUpdate(caseId).orElseThrow(CaseService::unknown);
        workCase.requireOpen();
        return workCase;
    }

    private void audit(AuditAction action, AccountView caller, UUID caseId, Map<String, String> metadata) {
        auditService.record(action, caller.id(), null, "work_case", caseId, metadata);
    }

    private static ResourceNotFoundException unknown() {
        return new ResourceNotFoundException("This case does not exist.");
    }

    private CaseView summary(WorkCase workCase) {
        return new CaseView(
                workCase.getId(),
                workCase.getKind(),
                workCase.isCritical(),
                workCase.getCause(),
                workCase.getAreaId(),
                coverageService.marketOf(workCase.getAreaId()),
                workCase.getWeek(),
                workCase.getDeadline(),
                Duration.between(clock.instant(), workCase.getDeadline()).toMinutes(),
                workCase.getCustomerMealIds().size(),
                caseOutcomes.unsettled(workCase).size(),
                workCase.getOwnerId() == null
                        ? null
                        : userAccountService
                                .displayNames(List.of(workCase.getOwnerId()))
                                .get(workCase.getOwnerId()));
    }

    private CaseDetailView detail(WorkCase workCase) {
        List<ConfirmedMeal> meals = mealProgressService.of(workCase.getCustomerMealIds());
        Set<UUID> unsettled =
                caseOutcomes.unsettled(workCase).stream().map(ConfirmedMeal::id).collect(Collectors.toSet());
        Map<UUID, String> names = userAccountService.displayNames(
                meals.stream().map(ConfirmedMeal::userId).collect(Collectors.toSet()));
        IngredientFacts substitute = workCase.getSubstituteId() == null
                ? null
                : ingredientFactsService.of(List.of(workCase.getSubstituteId())).get(workCase.getSubstituteId());
        String market = coverageService.marketOf(workCase.getAreaId());
        return new CaseDetailView(
                summary(workCase),
                workCase.getPhoto() != null,
                substitute == null ? null : suggestion(workCase, substitute),
                meals.stream()
                        .map(meal -> new CaseMealView(
                                meal.id(),
                                names.get(meal.userId()),
                                meal.name(),
                                meal.serviceDate(),
                                meal.status(),
                                !unsettled.contains(meal.id()),
                                substitute == null
                                        ? null
                                        : substituteCheck
                                                .conflict(meal.userId(), substitute, market)
                                                .orElse(null)))
                        .toList());
    }

    private SubstituteView suggestion(WorkCase workCase, IngredientFacts substitute) {
        Set<Allergen> added = new TreeSet<>(substitute.allergens());
        batchRepository.findByHeldBy(workCase.getId()).stream()
                .findFirst()
                .ifPresent(batch -> added.removeAll(batchSheets.of(batch).allergens()));
        return new SubstituteView(
                ingredientFactsService
                        .of(List.of(workCase.getReplaceId()))
                        .get(workCase.getReplaceId())
                        .name(),
                substitute.name(),
                added);
    }
}
