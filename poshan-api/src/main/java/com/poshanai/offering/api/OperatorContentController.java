package com.poshanai.offering.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.offering.ContentKind;
import com.poshanai.offering.ContentPublicationService;
import com.poshanai.offering.IngredientRequestView;
import com.poshanai.offering.IngredientSupportService;
import com.poshanai.offering.LicenceFile;
import com.poshanai.offering.MealAdministrationService;
import com.poshanai.offering.MealInput;
import com.poshanai.offering.MealOffer;
import com.poshanai.offering.QuantityUnit;
import com.poshanai.offering.ReviewChecklist;
import com.poshanai.offering.ReviewItemView;
import com.poshanai.offering.ReviewSheetService;
import com.poshanai.offering.ReviewSheetView;
import com.poshanai.offering.SellableRecipeView;
import com.poshanai.platform.ConditionalOnCommercial;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Reviewing content, and turning published recipes into meals with a price. */
@RestController
@RequestMapping("/api/v1/operator")
@ConditionalOnCommercial
@RequiredArgsConstructor
class OperatorContentController {

    record ReviewRequest(
            @NotNull @Valid ReviewChecklist checklist,
            @NotNull Boolean approve,
            @Size(max = 2000) @Schema(nullable = true) String reason) {}

    record BlockRequest(@NotBlank @Size(max = 1000) String reason) {}

    record CreateMealRequest(
            @NotNull UUID recipeId,
            @NotBlank @Size(max = 2) String market,
            @NotNull @Valid MealInput meal) {}

    record ActivateRequest(@NotNull Boolean active) {}

    record WeightRequest(
            @NotNull QuantityUnit unit, @NotNull @Positive BigDecimal grams) {}

    record AnswerRequest(
            @Schema(nullable = true) UUID ingredientId,
            @NotBlank @Size(max = 500) String answer) {}

    private final CallerAccounts callerAccounts;
    private final ContentPublicationService contentPublicationService;
    private final ReviewSheetService reviewSheetService;
    private final MealAdministrationService mealAdministrationService;
    private final IngredientSupportService ingredientSupportService;

    @GetMapping("/content/queue")
    List<ReviewItemView> reviewQueue(Authentication authentication) {
        return contentPublicationService.queue(callerAccounts.of(authentication));
    }

    @GetMapping("/content/changed-since-review")
    List<ReviewItemView> changedSinceReview(Authentication authentication) {
        return contentPublicationService.changedSinceReview(callerAccounts.of(authentication));
    }

    @GetMapping("/content/{kind}/{id}")
    ReviewSheetView reviewSheet(Authentication authentication, @PathVariable ContentKind kind, @PathVariable UUID id) {
        return reviewSheetService.open(callerAccounts.of(authentication), kind, id);
    }

    /** Always a download, never shown inline: the file comes from outside. */
    @GetMapping("/recipe-versions/{versionId}/licence")
    ResponseEntity<byte[]> openLicence(Authentication authentication, @PathVariable UUID versionId) {
        LicenceFile file = reviewSheetService.licence(callerAccounts.of(authentication), versionId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType(file.contentType()))
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"licence\"")
                .body(file.content());
    }

    @PostMapping("/content/{kind}/{id}/review")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void reviewContent(
            Authentication authentication,
            @PathVariable ContentKind kind,
            @PathVariable UUID id,
            @Valid @RequestBody ReviewRequest request) {
        contentPublicationService.review(
                callerAccounts.of(authentication), kind, id, request.checklist(), request.approve(), request.reason());
    }

    @PostMapping("/recipe-versions/{versionId}/safety-block")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void blockForSafety(
            Authentication authentication, @PathVariable UUID versionId, @Valid @RequestBody BlockRequest request) {
        contentPublicationService.blockForSafety(callerAccounts.of(authentication), versionId, request.reason());
    }

    @GetMapping("/meals")
    List<MealOffer> allMeals(Authentication authentication) {
        return mealAdministrationService.all(callerAccounts.of(authentication));
    }

    @GetMapping("/meals/recipes")
    List<SellableRecipeView> recipesWithoutMeal(Authentication authentication) {
        return mealAdministrationService.recipesWithoutMeal(callerAccounts.of(authentication));
    }

    @PostMapping("/meals")
    @ResponseStatus(HttpStatus.CREATED)
    MealOffer createMeal(Authentication authentication, @Valid @RequestBody CreateMealRequest request) {
        return mealAdministrationService.create(
                callerAccounts.of(authentication), request.recipeId(), request.market(), request.meal());
    }

    @PutMapping("/meals/{mealId}")
    MealOffer changeMeal(
            Authentication authentication, @PathVariable UUID mealId, @Valid @RequestBody MealInput request) {
        return mealAdministrationService.change(callerAccounts.of(authentication), mealId, request);
    }

    @PostMapping("/meals/{mealId}/activation")
    MealOffer activateMeal(
            Authentication authentication, @PathVariable UUID mealId, @Valid @RequestBody ActivateRequest request) {
        return mealAdministrationService.activate(callerAccounts.of(authentication), mealId, request.active());
    }

    @PutMapping("/ingredients/{ingredientId}/weights")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void setIngredientWeight(
            Authentication authentication, @PathVariable UUID ingredientId, @Valid @RequestBody WeightRequest request) {
        ingredientSupportService.setWeight(
                callerAccounts.of(authentication), ingredientId, request.unit(), request.grams());
    }

    @GetMapping("/ingredient-requests")
    List<IngredientRequestView> openIngredientRequests(Authentication authentication) {
        return ingredientSupportService.open(callerAccounts.of(authentication));
    }

    @PostMapping("/ingredient-requests/{requestId}/answer")
    IngredientRequestView answerIngredientRequest(
            Authentication authentication, @PathVariable UUID requestId, @Valid @RequestBody AnswerRequest request) {
        return ingredientSupportService.answer(
                callerAccounts.of(authentication), requestId, request.ingredientId(), request.answer());
    }
}
