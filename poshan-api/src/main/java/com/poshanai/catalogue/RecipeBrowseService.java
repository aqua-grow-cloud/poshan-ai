package com.poshanai.catalogue;

import com.poshanai.catalogue.internal.PublishedRecipeViews;
import com.poshanai.catalogue.internal.Recipe;
import com.poshanai.catalogue.internal.RecipeRepository;
import com.poshanai.platform.ResourceNotFoundException;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Published recipes for everyone who is signed in. The catalogue holds no personal data, so there is no
 * family or role to check; drafts and reviewed recipes simply do not exist from this side.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class RecipeBrowseService {

    private static final int NO_TIME_LIMIT = Integer.MAX_VALUE;

    private final RecipeRepository recipeRepository;
    private final PublishedRecipeViews publishedRecipeViews;

    @Transactional(readOnly = true)
    public List<RecipeCardView> search(RecipeFilter filter) {
        List<Recipe> matching = recipeRepository.searchPublished(
                likePattern(filter.text()),
                filter.cuisine() == null ? "" : filter.cuisine().strip().toLowerCase(Locale.ROOT),
                filter.maxMinutes() == null ? NO_TIME_LIMIT : filter.maxMinutes());
        List<Recipe> withDiet = filter.diet() == null
                ? matching
                : matching.stream()
                        .filter(recipe -> recipe.getDietTags().contains(filter.diet()))
                        .toList();
        return publishedRecipeViews.cards(withDiet);
    }

    @Transactional(readOnly = true)
    public PublishedRecipeView get(UUID recipeId) {
        Recipe recipe = recipeRepository
                .findById(recipeId)
                .filter(found -> found.getStatus() == ReviewStatus.PUBLISHED)
                .orElseThrow(() -> new ResourceNotFoundException("This recipe does not exist."));
        return publishedRecipeViews.detail(recipe);
    }

    /** Matches anywhere in the name; the user's own % and _ are taken literally. */
    private static String likePattern(String text) {
        if (text == null || text.isBlank()) {
            return "%";
        }
        String escaped = text.strip()
                .toLowerCase(Locale.ROOT)
                .replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
