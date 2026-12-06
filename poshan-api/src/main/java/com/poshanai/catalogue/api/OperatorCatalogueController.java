package com.poshanai.catalogue.api;

import com.poshanai.catalogue.AttributeClassView;
import com.poshanai.catalogue.AttributeKind;
import com.poshanai.catalogue.AttributeOptionInput;
import com.poshanai.catalogue.AttributeService;
import com.poshanai.catalogue.CatalogueFile;
import com.poshanai.catalogue.CatalogueImportService;
import com.poshanai.catalogue.CategoryService;
import com.poshanai.catalogue.CategoryView;
import com.poshanai.catalogue.ImportReport;
import com.poshanai.catalogue.IngredientDetailView;
import com.poshanai.catalogue.IngredientReviewService;
import com.poshanai.catalogue.IngredientSummaryView;
import com.poshanai.catalogue.RecipeDetailView;
import com.poshanai.catalogue.RecipeReviewService;
import com.poshanai.catalogue.RecipeSummaryView;
import com.poshanai.catalogue.ReviewStatus;
import com.poshanai.identity.AccountView;
import com.poshanai.identity.UserAccountService;
import com.poshanai.identity.api.CurrentUserMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/** The operator's side of the catalogue: import a file, review ingredients and recipes, publish them. */
@RestController
@RequestMapping("/api/v1/operator")
@RequiredArgsConstructor
class OperatorCatalogueController {

    record StatusRequest(@NotNull ReviewStatus status) {}

    /** At most as many ids as one import file can hold ingredients. */
    record BulkStatusRequest(
            @NotEmpty @Size(max = 500) Set<@NotNull UUID> ids,
            @NotNull ReviewStatus status) {}

    record CategoryRequest(@NotBlank @Size(max = 80) String name, UUID parentId) {}

    record ClassifyRequest(@NotNull @Size(max = 50) Set<@NotNull UUID> categoryIds) {}

    record ClassRequest(
            @NotBlank @Size(max = 80) String name,
            @NotNull @Size(max = 50) Set<@NotNull UUID> categoryIds) {}

    record NewAttributeRequest(
            @NotBlank @Size(max = 80) String name,
            @NotNull AttributeKind kind,
            @Size(max = 30) List<@NotBlank @Size(max = 80) String> labels) {}

    record OptionRequest(UUID id, @NotBlank @Size(max = 80) String label) {}

    record AttributeRequest(
            @NotBlank @Size(max = 80) String name,
            @NotNull @Size(max = 30) List<@Valid @NotNull OptionRequest> options) {}

    record DescribeRequest(@NotNull @Size(max = 100) Set<@NotNull UUID> optionIds) {}

    private final CategoryService categoryService;
    private final AttributeService attributeService;
    private final CurrentUserMapper currentUserMapper;
    private final UserAccountService userAccountService;
    private final CatalogueImportService catalogueImportService;
    private final RecipeReviewService recipeReviewService;
    private final IngredientReviewService ingredientReviewService;

    /** 200 when the file was applied; 422 with the full list of problems when it was refused and nothing changed. */
    @PostMapping("/catalogue/import")
    ResponseEntity<ImportReport> importCatalogue(
            Authentication authentication, @Valid @RequestBody CatalogueFile file) {
        ImportReport report = catalogueImportService.importCatalogue(caller(authentication), file);
        return report.applied()
                ? ResponseEntity.ok(report)
                : ResponseEntity.status(HttpStatus.UNPROCESSABLE_CONTENT).body(report);
    }

    @GetMapping("/recipes")
    List<RecipeSummaryView> recipes(
            Authentication authentication, @RequestParam(required = false) ReviewStatus status) {
        return recipeReviewService.list(caller(authentication), status);
    }

    @GetMapping("/recipes/{recipeId}")
    RecipeDetailView recipe(Authentication authentication, @PathVariable UUID recipeId) {
        return recipeReviewService.detail(caller(authentication), recipeId);
    }

    @PostMapping("/recipes/{recipeId}/status")
    RecipeDetailView changeRecipeStatus(
            Authentication authentication, @PathVariable UUID recipeId, @Valid @RequestBody StatusRequest request) {
        return recipeReviewService.changeStatus(caller(authentication), recipeId, request.status());
    }

    @GetMapping("/ingredients")
    List<IngredientSummaryView> ingredients(
            Authentication authentication, @RequestParam(required = false) ReviewStatus status) {
        return ingredientReviewService.list(caller(authentication), status);
    }

    @GetMapping("/ingredients/{ingredientId}")
    IngredientDetailView ingredient(Authentication authentication, @PathVariable UUID ingredientId) {
        return ingredientReviewService.detail(caller(authentication), ingredientId);
    }

    @PostMapping("/ingredients/{ingredientId}/status")
    IngredientDetailView changeIngredientStatus(
            Authentication authentication, @PathVariable UUID ingredientId, @Valid @RequestBody StatusRequest request) {
        return ingredientReviewService.changeStatus(caller(authentication), ingredientId, request.status());
    }

    /** All or none: 409 naming the ingredients that cannot make the move, and nothing is changed. */
    @PostMapping("/ingredients/status")
    List<IngredientSummaryView> changeIngredientStatuses(
            Authentication authentication, @Valid @RequestBody BulkStatusRequest request) {
        return ingredientReviewService.changeStatuses(caller(authentication), request.ids(), request.status());
    }

    @GetMapping("/categories")
    List<CategoryView> categories(Authentication authentication) {
        return categoryService.manage(caller(authentication));
    }

    /** Each of these answers with the whole tree as it is afterwards. */
    @PostMapping("/categories")
    List<CategoryView> createCategory(Authentication authentication, @Valid @RequestBody CategoryRequest request) {
        return categoryService.create(caller(authentication), request.name(), request.parentId());
    }

    @PutMapping("/categories/{categoryId}")
    List<CategoryView> updateCategory(
            Authentication authentication, @PathVariable UUID categoryId, @Valid @RequestBody CategoryRequest request) {
        return categoryService.update(caller(authentication), categoryId, request.name(), request.parentId());
    }

    @DeleteMapping("/categories/{categoryId}")
    List<CategoryView> deleteCategory(Authentication authentication, @PathVariable UUID categoryId) {
        return categoryService.delete(caller(authentication), categoryId);
    }

    /** Replaces the categories of one recipe, in any review state. */
    @PutMapping("/recipes/{recipeId}/categories")
    RecipeDetailView classifyRecipe(
            Authentication authentication, @PathVariable UUID recipeId, @Valid @RequestBody ClassifyRequest request) {
        return categoryService.classify(caller(authentication), recipeId, request.categoryIds());
    }

    @PostMapping("/attribute-classes")
    List<AttributeClassView> createClass(Authentication authentication, @Valid @RequestBody ClassRequest request) {
        return attributeService.createClass(caller(authentication), request.name(), request.categoryIds());
    }

    @PutMapping("/attribute-classes/{classId}")
    List<AttributeClassView> updateClass(
            Authentication authentication, @PathVariable UUID classId, @Valid @RequestBody ClassRequest request) {
        return attributeService.updateClass(caller(authentication), classId, request.name(), request.categoryIds());
    }

    @DeleteMapping("/attribute-classes/{classId}")
    List<AttributeClassView> deleteClass(Authentication authentication, @PathVariable UUID classId) {
        return attributeService.deleteClass(caller(authentication), classId);
    }

    @PostMapping("/attribute-classes/{classId}/attributes")
    List<AttributeClassView> createAttribute(
            Authentication authentication,
            @PathVariable UUID classId,
            @Valid @RequestBody NewAttributeRequest request) {
        return attributeService.createAttribute(
                caller(authentication), classId, request.name(), request.kind(), request.labels());
    }

    @PutMapping("/attributes/{attributeId}")
    List<AttributeClassView> updateAttribute(
            Authentication authentication,
            @PathVariable UUID attributeId,
            @Valid @RequestBody AttributeRequest request) {
        return attributeService.updateAttribute(
                caller(authentication),
                attributeId,
                request.name(),
                request.options().stream()
                        .map(option -> new AttributeOptionInput(option.id(), option.label()))
                        .toList());
    }

    @DeleteMapping("/attributes/{attributeId}")
    List<AttributeClassView> deleteAttribute(Authentication authentication, @PathVariable UUID attributeId) {
        return attributeService.deleteAttribute(caller(authentication), attributeId);
    }

    /** Replaces the attribute values of one recipe, in any review state. */
    @PutMapping("/recipes/{recipeId}/attributes")
    RecipeDetailView describeRecipe(
            Authentication authentication, @PathVariable UUID recipeId, @Valid @RequestBody DescribeRequest request) {
        return attributeService.describe(caller(authentication), recipeId, request.optionIds());
    }

    private AccountView caller(Authentication authentication) {
        return userAccountService.find(currentUserMapper.toCurrentUser(authentication));
    }
}
