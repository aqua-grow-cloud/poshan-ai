package com.poshanai.fulfilment.internal;

import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.IngredientFacts;
import com.poshanai.catalogue.IngredientFactsService;
import com.poshanai.offering.CookingSheet;
import com.poshanai.offering.CookingSheetService;
import com.poshanai.offering.DietRules;
import com.poshanai.offering.IngredientNeed;
import com.poshanai.servicearea.CoverageService;
import java.math.BigDecimal;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** The recipe of a batch, with an approved replacement of an ingredient worked in. */
@Component
@RequiredArgsConstructor
public class BatchSheets {

    private final CookingSheetService cookingSheetService;
    private final IngredientFactsService ingredientFactsService;
    private final DietRules dietRules;
    private final CoverageService coverageService;

    public CookingSheet of(Batch batch) {
        CookingSheet sheet = cookingSheetService.of(batch.getMealId(), batch.getRecipeVersionId());
        if (batch.getSubstituteId() == null) {
            return sheet;
        }
        IngredientFacts substitute =
                ingredientFactsService.of(List.of(batch.getSubstituteId())).get(batch.getSubstituteId());
        // Warnings are only ever added (BR-13).
        Set<Allergen> allergens = new HashSet<>(sheet.allergens());
        allergens.addAll(substitute.allergens());
        String market = coverageService.marketOf(batch.getAreaId());
        Set<DietTag> diets = sheet.diets().stream()
                .filter(diet -> dietRules.allows(diet, substitute, market))
                .collect(Collectors.toSet());
        return new CookingSheet(
                sheet.name(),
                sheet.cuisine(),
                sheet.portionG(),
                sheet.packaging(),
                sheet.useByDays(),
                sheet.steps(),
                sheet.storage(),
                sheet.maxStorageCelsius(),
                sheet.minCoreCelsius(),
                sheet.reheating(),
                allergens,
                diets,
                sheet.needs().stream()
                        .map(need -> need.ingredientId().equals(batch.getReplacedId())
                                ? new IngredientNeed(substitute.id(), substitute.name(), need.gramsPerPortion())
                                : need)
                        .toList());
    }

    /** Why these temperatures do not allow packing; empty when they do. */
    public static Optional<String> temperatureProblem(CookingSheet sheet, BigDecimal core, BigDecimal chilled) {
        if (core != null && sheet.minCoreCelsius() != null && core.compareTo(sheet.minCoreCelsius()) < 0) {
            return Optional.of("The core has to reach "
                    + sheet.minCoreCelsius().stripTrailingZeros().toPlainString()
                    + " °C. Cook it longer or throw it away.");
        }
        if (chilled != null && sheet.maxStorageCelsius() != null && chilled.compareTo(sheet.maxStorageCelsius()) > 0) {
            return Optional.of("It has to be chilled to "
                    + sheet.maxStorageCelsius().stripTrailingZeros().toPlainString()
                    + " °C or less. Chill it further or throw it away.");
        }
        return Optional.empty();
    }
}
