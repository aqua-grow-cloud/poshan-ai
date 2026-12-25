package com.poshanai.catalogue;

import com.poshanai.catalogue.internal.CompositionSource;
import com.poshanai.catalogue.internal.CompositionSourceRepository;
import com.poshanai.catalogue.internal.Ingredient;
import com.poshanai.catalogue.internal.IngredientComposition;
import com.poshanai.catalogue.internal.IngredientCompositionRepository;
import com.poshanai.catalogue.internal.IngredientRepository;
import com.poshanai.nutrition.Per100g;
import java.time.Instant;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class IngredientFactsService {

    private final IngredientRepository ingredientRepository;
    private final IngredientCompositionRepository ingredientCompositionRepository;
    private final CompositionSourceRepository compositionSourceRepository;

    /** Facts by ingredient id, in whatever review state the ingredients are; unknown ids are left out. */
    @Transactional(readOnly = true)
    public Map<UUID, IngredientFacts> of(Collection<UUID> ingredientIds) {
        if (ingredientIds.isEmpty()) {
            return Map.of();
        }
        Set<UUID> ids = Set.copyOf(ingredientIds);
        Map<UUID, IngredientComposition> compositions =
                ingredientCompositionRepository.findAllByIngredientIdIn(ids).stream()
                        .collect(Collectors.toMap(IngredientComposition::getIngredientId, Function.identity()));
        Map<UUID, String> sources = compositions.values().stream()
                .map(IngredientComposition::getSourceId)
                .distinct()
                .flatMap(id -> compositionSourceRepository.findById(id).stream())
                .collect(Collectors.toMap(
                        CompositionSource::getId, source -> source.getName() + " " + source.getVersion()));
        return ingredientRepository.findAllByIdIn(ids).stream()
                .map(ingredient -> facts(ingredient, compositions.get(ingredient.getId()), sources))
                .collect(Collectors.toMap(IngredientFacts::id, Function.identity()));
    }

    private static IngredientFacts facts(
            Ingredient ingredient, IngredientComposition composition, Map<UUID, String> sources) {
        Instant changedAt = composition != null && composition.getUpdatedAt().isAfter(ingredient.getUpdatedAt())
                ? composition.getUpdatedAt()
                : ingredient.getUpdatedAt();
        return new IngredientFacts(
                ingredient.getId(),
                ingredient.getName(),
                ingredient.getStatus() == ReviewStatus.PUBLISHED,
                ingredient.getDietClass(),
                Set.copyOf(ingredient.getAllergens()),
                composition == null
                        ? Per100g.UNKNOWN
                        : new Per100g(
                                composition.getProteinG(),
                                composition.getCarbsG(),
                                composition.getFatG(),
                                composition.getFibreG()),
                composition == null ? "" : sources.getOrDefault(composition.getSourceId(), ""),
                changedAt);
    }
}
