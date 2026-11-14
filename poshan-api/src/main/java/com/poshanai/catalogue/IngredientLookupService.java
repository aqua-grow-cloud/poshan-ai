package com.poshanai.catalogue;

import com.poshanai.catalogue.internal.Ingredient;
import com.poshanai.catalogue.internal.IngredientRepository;
import com.poshanai.catalogue.internal.LikePatterns;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ingredient names for other modules and for pickers: search the published ones, check that ids are published,
 * and turn ids back into names. Names are not personal data; what a person chose to exclude is, and that stays in
 * the module that stores it.
 */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class IngredientLookupService {

    private static final int MAX_RESULTS = 50;

    private final IngredientRepository ingredientRepository;

    /** Published ingredients whose name contains the text, at most {@value #MAX_RESULTS}. */
    @Transactional(readOnly = true)
    public List<IngredientOptionView> searchPublished(String text) {
        return ingredientRepository.searchPublished(LikePatterns.containing(text)).stream()
                .limit(MAX_RESULTS)
                .map(IngredientLookupService::toOption)
                .toList();
    }

    /** The ids from the given ones that are published ingredients right now. */
    @Transactional(readOnly = true)
    public Set<UUID> publishedAmong(Collection<UUID> ingredientIds) {
        if (ingredientIds.isEmpty()) {
            return Set.of();
        }
        return ingredientRepository.findAllByIdIn(ingredientIds).stream()
                .filter(ingredient -> ingredient.getStatus() == ReviewStatus.PUBLISHED)
                .map(Ingredient::getId)
                .collect(Collectors.toSet());
    }

    /** Names for the given ids, in whatever state the ingredients are; unknown ids are left out. */
    @Transactional(readOnly = true)
    public List<IngredientOptionView> namesOf(Collection<UUID> ingredientIds) {
        if (ingredientIds.isEmpty()) {
            return List.of();
        }
        return ingredientRepository.findAllByIdIn(ingredientIds).stream()
                .map(IngredientLookupService::toOption)
                .sorted(java.util.Comparator.comparing(IngredientOptionView::name))
                .toList();
    }

    private static IngredientOptionView toOption(Ingredient ingredient) {
        return new IngredientOptionView(ingredient.getId(), ingredient.getName());
    }
}
