package com.poshanai.offering;

import com.poshanai.audit.AuditAction;
import com.poshanai.audit.AuditService;
import com.poshanai.catalogue.IngredientLookupService;
import com.poshanai.identity.AccountView;
import com.poshanai.offering.internal.ClaimCheck;
import com.poshanai.offering.internal.OfferedRecipe;
import com.poshanai.offering.internal.OfferedRecipeRepository;
import com.poshanai.offering.internal.RecipeAnalyser;
import com.poshanai.offering.internal.RecipeAnalysis;
import com.poshanai.offering.internal.RecipePublicationRules;
import com.poshanai.offering.internal.RecipeVersion;
import com.poshanai.offering.internal.RecipeVersionRepository;
import com.poshanai.platform.BusinessRuleViolationException;
import com.poshanai.platform.InvalidInputException;
import com.poshanai.platform.ResourceNotFoundException;
import com.poshanai.platform.UploadedFiles;
import java.time.Clock;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Recipes of a nutritionist. Only the owner's organisation edits them, and only while they are drafts. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class RecipeService {

    private final OfferedRecipeRepository offeredRecipeRepository;
    private final RecipeVersionRepository recipeVersionRepository;
    private final IngredientLookupService ingredientLookupService;
    private final RecipeAnalyser recipeAnalyser;
    private final AuthorAccessService authorAccessService;
    private final AuditService auditService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public List<RecipeVersionView> mine(AccountView caller, UUID organisationId) {
        authorAccessService.requireAuthor(caller, organisationId);
        return recipeVersionRepository.findByOrganisationIdOrderByNameAscVersionNoDesc(organisationId).stream()
                .map(this::toView)
                .toList();
    }

    /** For the author at any time, and for a reviewer once it was submitted. */
    @Transactional(readOnly = true)
    public RecipeVersionView version(AccountView caller, UUID versionId) {
        RecipeVersion version = find(versionId);
        authorAccessService.requireAuthorOrReviewer(
                caller, version.getOrganisationId(), version.getReview().getStatus());
        return toView(version);
    }

    /** Without a check of rights, for {@link ReviewSheetService}. A draft counts as not existing. */
    @Transactional(readOnly = true)
    RecipeVersionView forReview(UUID versionId) {
        RecipeVersion version = find(versionId);
        if (version.getReview().getStatus() == ContentStatus.DRAFT) {
            throw new ResourceNotFoundException("This recipe does not exist.");
        }
        return toView(version);
    }

    @Transactional
    public RecipeVersionView create(AccountView caller, UUID organisationId, RecipeInput input) {
        authorAccessService.requireAuthor(caller, organisationId);
        requireKnownIngredients(input);
        OfferedRecipe recipe = new OfferedRecipe(organisationId, clock.instant());
        recipe.share(input.shared());
        offeredRecipeRepository.save(recipe);
        RecipeVersion version = recipeVersionRepository.save(
                new RecipeVersion(recipe.getId(), organisationId, 1, input, clock.instant()));
        record(AuditAction.CONTENT_CREATED, caller, version);
        return toView(version);
    }

    @Transactional
    public RecipeVersionView edit(AccountView caller, UUID versionId, long editVersion, RecipeInput input) {
        RecipeVersion version = own(caller, versionId);
        AuthorAccessService.requireUnchanged(editVersion, version.getVersion());
        requireKnownIngredients(input);
        version.edit(input, clock.instant());
        offeredRecipeRepository.findById(version.getRecipeId()).orElseThrow().share(input.shared());
        return toView(recipeVersionRepository.saveAndFlush(version));
    }

    /** Copies what is published into a new draft; the published version stays as it is. */
    @Transactional
    public RecipeVersionView newVersion(AccountView caller, UUID versionId) {
        RecipeVersion from = own(caller, versionId);
        offeredRecipeRepository.findByIdForUpdate(from.getRecipeId()).orElseThrow();
        List<RecipeVersion> all = recipeVersionRepository.findByRecipeIdOrderByVersionNoDesc(from.getRecipeId());
        if (all.stream()
                .anyMatch(version -> !version.getReview().getStatus().isReleased()
                        && version.getReview().getStatus() != ContentStatus.WITHDRAWN)) {
            throw new BusinessRuleViolationException("There is already a newer version that is not published yet.");
        }
        RecipeVersion draft = new RecipeVersion(
                from.getRecipeId(),
                from.getOrganisationId(),
                all.getFirst().getVersionNo() + 1,
                contentOf(from),
                clock.instant());
        if (from.getLicenceFile() != null) {
            draft.attachLicence(from.getLicenceFileType(), from.getLicenceFile(), clock.instant());
        }
        recipeVersionRepository.save(draft);
        record(AuditAction.CONTENT_CREATED, caller, draft);
        return toView(draft);
    }

    @Transactional
    public RecipeVersionView attachLicence(AccountView caller, UUID versionId, String contentType, byte[] file) {
        RecipeVersion version = own(caller, versionId);
        UploadedFiles.check(contentType, file);
        version.attachLicence(contentType, file, clock.instant());
        return toView(recipeVersionRepository.saveAndFlush(version));
    }

    private void requireKnownIngredients(RecipeInput input) {
        Set<UUID> used =
                input.lines().stream().map(RecipeLineInput::ingredientId).collect(Collectors.toSet());
        if (ingredientLookupService.namesOf(used).size() != used.size()) {
            throw new InvalidInputException("At least one of these ingredients is not in the catalogue.");
        }
    }

    private RecipeVersion own(AccountView caller, UUID versionId) {
        RecipeVersion version = find(versionId);
        authorAccessService.requireAuthor(caller, version.getOrganisationId());
        return version;
    }

    private RecipeVersion find(UUID versionId) {
        return recipeVersionRepository
                .findById(versionId)
                .orElseThrow(() -> new ResourceNotFoundException("This recipe does not exist."));
    }

    private void record(AuditAction action, AccountView caller, RecipeVersion version) {
        auditService.recordForOrganisation(
                action,
                caller.id(),
                version.getOrganisationId(),
                "recipe_version",
                version.getId(),
                Map.of("versionNo", String.valueOf(version.getVersionNo())));
    }

    private RecipeVersionView toView(RecipeVersion version) {
        RecipeAnalysis analysis = recipeAnalyser.analyse(version);
        return new RecipeVersionView(
                version.getId(),
                version.getRecipeId(),
                version.getOrganisationId(),
                version.getVersionNo(),
                version.getVersion() == null ? 0 : version.getVersion(),
                version.getReview().getStatus(),
                version.getReview().getReason(),
                contentOf(version),
                version.getLicenceFile() != null,
                analysis.perServing().perServing(),
                analysis.perServing().missing(),
                analysis.dataSources(),
                analysis.allergens(),
                analysis.diets(),
                RecipePublicationRules.problems(version, analysis, LocalDate.now(clock)),
                ClaimCheck.claimsIn(version.allText()));
    }

    private RecipeInput contentOf(RecipeVersion version) {
        return new RecipeInput(
                version.getName(),
                version.getDescription(),
                version.getCategory(),
                version.getCuisine(),
                version.getPrepMinutes(),
                version.getCookMinutes(),
                version.getServings(),
                version.getServingSizeG(),
                version.isForSale(),
                version.getLines().stream()
                        .map(line -> new RecipeLineInput(
                                line.getIngredientId(),
                                line.getQuantity(),
                                line.getUnit(),
                                line.getLossPercent(),
                                line.getNote()))
                        .toList(),
                List.copyOf(version.getSteps()),
                Set.copyOf(version.getExtraAllergens()),
                version.getStorage(),
                version.getMaxStorageCelsius(),
                version.getMinCoreCelsius(),
                version.getShelfLifeDays(),
                version.getReheating(),
                version.getMediaUrl(),
                offeredRecipeRepository
                        .findById(version.getRecipeId())
                        .map(OfferedRecipe::isShared)
                        .orElse(false),
                new SourceInput(
                        version.getSourceType(),
                        version.getSourceTitle(),
                        version.getSourceAuthor(),
                        version.getSourceLink(),
                        version.getLicence(),
                        version.getLicenceUntil(),
                        version.isLicenceUnlimited(),
                        version.isCommercialRights(),
                        version.isRightsDeclared()));
    }
}
