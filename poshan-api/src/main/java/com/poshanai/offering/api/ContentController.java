package com.poshanai.offering.api;

import com.poshanai.identity.api.CallerAccounts;
import com.poshanai.offering.ContentKind;
import com.poshanai.offering.ContentPublicationService;
import com.poshanai.offering.IngredientRequestView;
import com.poshanai.offering.IngredientSupportService;
import com.poshanai.offering.MealOffer;
import com.poshanai.offering.PlanInput;
import com.poshanai.offering.PlanService;
import com.poshanai.offering.PlanVersionView;
import com.poshanai.offering.RecipeInput;
import com.poshanai.offering.RecipeService;
import com.poshanai.offering.RecipeVersionView;
import com.poshanai.offering.ReferenceInput;
import com.poshanai.offering.ReferenceService;
import com.poshanai.offering.ReferenceView;
import com.poshanai.offering.WithdrawalImpact;
import com.poshanai.platform.ConditionalOnCommercial;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

/** What nutritionists do with their recipes, plans and references. */
@RestController
@RequestMapping("/api/v1")
@ConditionalOnCommercial
@RequiredArgsConstructor
class ContentController {

    record EditRecipeRequest(
            long editVersion, @NotNull @Valid RecipeInput content) {}

    record EditPlanRequest(long editVersion, @NotNull @Valid PlanInput content) {}

    record PublishRequest(@Schema(nullable = true) LocalDate firstWeek) {}

    record WithdrawRequest(@NotBlank @Size(max = 1000) String reason) {}

    record RetireRequest(@NotNull LocalDate from) {}

    record IngredientRequestRequest(
            @NotBlank @Size(max = 150) String name,
            @Size(max = 500) @Schema(nullable = true) String note) {}

    private final CallerAccounts callerAccounts;
    private final RecipeService recipeService;
    private final PlanService planService;
    private final ReferenceService referenceService;
    private final ContentPublicationService contentPublicationService;
    private final IngredientSupportService ingredientSupportService;

    @GetMapping("/organisations/{organisationId}/recipes")
    List<RecipeVersionView> myRecipes(Authentication authentication, @PathVariable UUID organisationId) {
        return recipeService.mine(callerAccounts.of(authentication), organisationId);
    }

    @PostMapping("/organisations/{organisationId}/recipes")
    @ResponseStatus(HttpStatus.CREATED)
    RecipeVersionView createOfferedRecipe(
            Authentication authentication, @PathVariable UUID organisationId, @Valid @RequestBody RecipeInput request) {
        return recipeService.create(callerAccounts.of(authentication), organisationId, request);
    }

    @GetMapping("/recipe-versions/{versionId}")
    RecipeVersionView recipeVersion(Authentication authentication, @PathVariable UUID versionId) {
        return recipeService.version(callerAccounts.of(authentication), versionId);
    }

    @PutMapping("/recipe-versions/{versionId}")
    RecipeVersionView editRecipeVersion(
            Authentication authentication,
            @PathVariable UUID versionId,
            @Valid @RequestBody EditRecipeRequest request) {
        return recipeService.edit(
                callerAccounts.of(authentication), versionId, request.editVersion(), request.content());
    }

    @PostMapping("/recipe-versions/{versionId}/next")
    @ResponseStatus(HttpStatus.CREATED)
    RecipeVersionView nextRecipeVersion(Authentication authentication, @PathVariable UUID versionId) {
        return recipeService.newVersion(callerAccounts.of(authentication), versionId);
    }

    @PostMapping(path = "/recipe-versions/{versionId}/licence", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    RecipeVersionView attachLicence(
            Authentication authentication, @PathVariable UUID versionId, @RequestPart MultipartFile file)
            throws IOException {
        return recipeService.attachLicence(
                callerAccounts.of(authentication), versionId, file.getContentType(), file.getBytes());
    }

    @GetMapping("/recipe-versions/{versionId}/impact")
    WithdrawalImpact withdrawalImpact(Authentication authentication, @PathVariable UUID versionId) {
        return contentPublicationService.impact(callerAccounts.of(authentication), versionId);
    }

    @GetMapping("/organisations/{organisationId}/plans")
    List<PlanVersionView> myPlans(Authentication authentication, @PathVariable UUID organisationId) {
        return planService.mine(callerAccounts.of(authentication), organisationId);
    }

    @GetMapping("/organisations/{organisationId}/plans/meals")
    List<MealOffer> mealsForPlans(Authentication authentication, @PathVariable UUID organisationId) {
        return planService.usableMeals(callerAccounts.of(authentication), organisationId);
    }

    @PostMapping("/organisations/{organisationId}/plans")
    @ResponseStatus(HttpStatus.CREATED)
    PlanVersionView createPlan(
            Authentication authentication, @PathVariable UUID organisationId, @Valid @RequestBody PlanInput request) {
        return planService.create(callerAccounts.of(authentication), organisationId, request);
    }

    @GetMapping("/plan-versions/{versionId}")
    PlanVersionView planVersion(Authentication authentication, @PathVariable UUID versionId) {
        return planService.version(callerAccounts.of(authentication), versionId);
    }

    @PutMapping("/plan-versions/{versionId}")
    PlanVersionView editPlanVersion(
            Authentication authentication, @PathVariable UUID versionId, @Valid @RequestBody EditPlanRequest request) {
        return planService.edit(callerAccounts.of(authentication), versionId, request.editVersion(), request.content());
    }

    @PostMapping("/plan-versions/{versionId}/next")
    @ResponseStatus(HttpStatus.CREATED)
    PlanVersionView nextPlanVersion(Authentication authentication, @PathVariable UUID versionId) {
        return planService.newVersion(callerAccounts.of(authentication), versionId);
    }

    @PostMapping("/plans/{planId}/retirement")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void retirePlan(
            Authentication authentication, @PathVariable UUID planId, @Valid @RequestBody RetireRequest request) {
        planService.retire(callerAccounts.of(authentication), planId, request.from());
    }

    @GetMapping("/organisations/{organisationId}/references")
    List<ReferenceView> myReferences(Authentication authentication, @PathVariable UUID organisationId) {
        return referenceService.mine(callerAccounts.of(authentication), organisationId);
    }

    @PostMapping("/organisations/{organisationId}/references")
    @ResponseStatus(HttpStatus.CREATED)
    ReferenceView createReference(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @Valid @RequestBody ReferenceInput request) {
        return referenceService.create(callerAccounts.of(authentication), organisationId, request);
    }

    @PutMapping("/references/{referenceId}")
    ReferenceView editReference(
            Authentication authentication, @PathVariable UUID referenceId, @Valid @RequestBody ReferenceInput request) {
        return referenceService.edit(callerAccounts.of(authentication), referenceId, request);
    }

    @PostMapping("/content/{kind}/{id}/submission")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void submitContent(Authentication authentication, @PathVariable ContentKind kind, @PathVariable UUID id) {
        contentPublicationService.submit(callerAccounts.of(authentication), kind, id);
    }

    @DeleteMapping("/content/{kind}/{id}/submission")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void takeContentBack(Authentication authentication, @PathVariable ContentKind kind, @PathVariable UUID id) {
        contentPublicationService.takeBack(callerAccounts.of(authentication), kind, id);
    }

    @PostMapping("/content/{kind}/{id}/publication")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void publishContent(
            Authentication authentication,
            @PathVariable ContentKind kind,
            @PathVariable UUID id,
            @Valid @RequestBody PublishRequest request) {
        contentPublicationService.publish(callerAccounts.of(authentication), kind, id, request.firstWeek());
    }

    @PostMapping("/content/{kind}/{id}/withdrawal")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void withdrawContent(
            Authentication authentication,
            @PathVariable ContentKind kind,
            @PathVariable UUID id,
            @Valid @RequestBody WithdrawRequest request) {
        contentPublicationService.withdraw(callerAccounts.of(authentication), kind, id, request.reason());
    }

    @GetMapping("/organisations/{organisationId}/ingredient-requests")
    List<IngredientRequestView> myIngredientRequests(Authentication authentication, @PathVariable UUID organisationId) {
        return ingredientSupportService.mine(callerAccounts.of(authentication), organisationId);
    }

    @PostMapping("/organisations/{organisationId}/ingredient-requests")
    @ResponseStatus(HttpStatus.CREATED)
    IngredientRequestView requestIngredient(
            Authentication authentication,
            @PathVariable UUID organisationId,
            @Valid @RequestBody IngredientRequestRequest request) {
        return ingredientSupportService.request(
                callerAccounts.of(authentication), organisationId, request.name(), request.note());
    }
}
