package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.CompositionView;
import com.poshanai.catalogue.IngredientDetailView;
import java.util.ArrayList;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Turns an ingredient into what the operator reviews: its composition with source, and what needs attention. */
@Component
@RequiredArgsConstructor
public class IngredientViews {

    private final IngredientCompositionRepository ingredientCompositionRepository;
    private final CompositionSourceRepository compositionSourceRepository;

    public IngredientDetailView detail(Ingredient ingredient) {
        List<String> warnings = new ArrayList<>();
        CompositionView composition = ingredientCompositionRepository
                .findByIngredientId(ingredient.getId())
                .map(values -> {
                    if (values.isMissingAnyValue()) {
                        warnings.add("Some composition values are missing.");
                    }
                    CompositionSource source = compositionSourceRepository
                            .findAllByIdIn(List.of(values.getSourceId()))
                            .getFirst();
                    return new CompositionView(
                            source.getName(),
                            source.getVersion(),
                            values.getSourceRecordRef(),
                            values.getKcal(),
                            values.getProteinG(),
                            values.getCarbsG(),
                            values.getFatG(),
                            values.getFibreG());
                })
                .orElse(null);
        if (composition == null) {
            warnings.add("There is no composition data.");
        }
        return new IngredientDetailView(
                ingredient.getId(),
                ingredient.getImportKey(),
                ingredient.getName(),
                ingredient.getGermanShelfName(),
                ingredient.getPurchaseChannel(),
                ingredient.getGroceryCategory(),
                ingredient.getDietClass(),
                ingredient.getStatus(),
                ingredient.getAllergens().stream().sorted().toList(),
                composition,
                warnings);
    }
}
