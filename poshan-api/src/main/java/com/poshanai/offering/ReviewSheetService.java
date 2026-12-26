package com.poshanai.offering;

import com.poshanai.catalogue.IngredientLookupService;
import com.poshanai.catalogue.IngredientOptionView;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.StaffAccessService;
import com.poshanai.identity.StaffPermission;
import com.poshanai.offering.internal.RecipeVersion;
import com.poshanai.offering.internal.RecipeVersionRepository;
import com.poshanai.offering.internal.Reference;
import com.poshanai.offering.internal.ReferenceRepository;
import com.poshanai.partner.NutritionistDirectoryService;
import com.poshanai.platform.ResourceNotFoundException;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** What a reviewer reads before deciding. Drafts stay with their author: for a reviewer they do not exist. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class ReviewSheetService {

    private final RecipeVersionRepository recipeVersionRepository;
    private final ReferenceRepository referenceRepository;
    private final RecipeService recipeService;
    private final PlanService planService;
    private final ReferenceService referenceService;
    private final MealOfferService mealOfferService;
    private final IngredientLookupService ingredientLookupService;
    private final NutritionistDirectoryService nutritionistDirectoryService;
    private final StaffAccessService staffAccessService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public ReviewSheetView open(AccountView caller, ContentKind kind, UUID id) {
        staffAccessService.require(caller, StaffPermission.CONTENT_REVIEW);
        return switch (kind) {
            case RECIPE -> recipe(id);
            case PLAN -> plan(id);
            case REFERENCE -> reference(id);
        };
    }

    @Transactional(readOnly = true)
    public LicenceFile licence(AccountView caller, UUID recipeVersionId) {
        staffAccessService.require(caller, StaffPermission.CONTENT_REVIEW);
        RecipeVersion version = recipeVersionRepository
                .findById(recipeVersionId)
                .filter(found -> found.getReview().getStatus() != ContentStatus.DRAFT)
                .filter(found -> found.getLicenceFile() != null)
                .orElseThrow(() -> new ResourceNotFoundException("There is no licence file."));
        return new LicenceFile(version.getLicenceFileType(), version.getLicenceFile());
    }

    private ReviewSheetView recipe(UUID id) {
        RecipeVersionView recipe = recipeService.forReview(id);
        Map<UUID, String> names = ingredientLookupService
                .namesOf(recipe.content().lines().stream()
                        .map(RecipeLineInput::ingredientId)
                        .collect(Collectors.toSet()))
                .stream()
                .collect(Collectors.toMap(IngredientOptionView::id, IngredientOptionView::name));
        return new ReviewSheetView(
                ContentKind.RECIPE,
                id,
                recipe.content().name(),
                nutritionistDirectoryService.of(recipe.organisationId()),
                recipe,
                null,
                null,
                names);
    }

    private ReviewSheetView plan(UUID id) {
        PlanVersionView plan = planService.forReview(id);
        Map<UUID, String> names = mealOfferService
                .findAll(
                        plan.content().slots().stream()
                                .map(PlanSlotInput::mealId)
                                .collect(Collectors.toSet()),
                        LocalDate.now(clock))
                .entrySet()
                .stream()
                .collect(Collectors.toMap(
                        Map.Entry::getKey, entry -> entry.getValue().name()));
        return new ReviewSheetView(
                ContentKind.PLAN,
                id,
                plan.content().name(),
                nutritionistDirectoryService.of(plan.organisationId()),
                null,
                plan,
                null,
                names);
    }

    private ReviewSheetView reference(UUID id) {
        Reference reference = referenceRepository
                .findById(id)
                .filter(found -> found.getReview().getStatus() != ContentStatus.DRAFT)
                .orElseThrow(() -> new ResourceNotFoundException("This reference does not exist."));
        ReferenceView view = referenceService.toView(reference);
        return new ReviewSheetView(
                ContentKind.REFERENCE, id, view.title(), view.sharedBy(), null, null, view, Map.of());
    }
}
