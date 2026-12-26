package com.poshanai.offering.internal;

import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.IngredientFacts;
import com.poshanai.catalogue.IngredientFactsService;
import com.poshanai.nutrition.IngredientAmount;
import com.poshanai.nutrition.NutritionService;
import com.poshanai.nutrition.Per100g;
import com.poshanai.offering.DietRules;
import com.poshanai.partner.OrganisationMarketService;
import java.math.BigDecimal;
import java.math.MathContext;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.UUID;
import java.util.function.Predicate;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class RecipeAnalyser {

    private static final BigDecimal HUNDRED = BigDecimal.valueOf(100);

    private final IngredientFactsService ingredientFactsService;
    private final IngredientUnits ingredientUnits;
    private final NutritionService nutritionService;
    private final DietRules dietRules;
    private final OrganisationMarketService organisationMarketService;

    /** For its author, by the rules of the author's country. */
    public RecipeAnalysis analyse(RecipeVersion recipe) {
        return analyse(recipe, recipe.getServingSizeG(), organisationMarketService.of(recipe.getOrganisationId()));
    }

    /**
     * @param portionG can differ from the recipe's own serving
     * @param market where it is sold, because diets do not mean the same everywhere
     */
    public RecipeAnalysis analyse(RecipeVersion recipe, int portionG, String market) {
        Map<UUID, IngredientFacts> facts = ingredientFactsService.of(
                recipe.getLines().stream().map(VersionLine::getIngredientId).toList());
        List<IngredientAmount> amounts = new ArrayList<>();
        List<String> withoutGrams = new ArrayList<>();
        for (VersionLine line : recipe.getLines()) {
            IngredientFacts ingredient = facts.get(line.getIngredientId());
            Optional<BigDecimal> grams = grossGrams(line);
            if (grams.isEmpty()) {
                withoutGrams.add(ingredient.name() + " (" + line.getUnit() + ")");
                amounts.add(new IngredientAmount(BigDecimal.ZERO, false, Per100g.UNKNOWN));
                continue;
            }
            BigDecimal eaten = grams.get()
                    .multiply(HUNDRED.subtract(BigDecimal.valueOf(line.getLossPercent())))
                    .divide(HUNDRED, MathContext.DECIMAL128)
                    .multiply(BigDecimal.valueOf(portionG))
                    .divide(
                            BigDecimal.valueOf((long) recipe.getServings() * recipe.getServingSizeG()),
                            MathContext.DECIMAL128);
            amounts.add(new IngredientAmount(eaten, false, ingredient.per100g()));
        }
        Set<Allergen> allergens = EnumSet.noneOf(Allergen.class);
        facts.values().forEach(ingredient -> allergens.addAll(ingredient.allergens()));
        allergens.addAll(recipe.getExtraAllergens());
        Map<UUID, String> notVegan = names(facts, ingredient -> !dietRules.allows(DietTag.VEGAN, ingredient, market));
        Map<UUID, String> notVegetarian =
                new HashMap<>(names(facts, ingredient -> !dietRules.allows(DietTag.VEGETARIAN, ingredient, market)));
        if (recipe.getExtraAllergens().contains(Allergen.EGGS) && dietRules.eggWarningRulesOutVegetarian(market)) {
            notVegetarian.put(recipe.getId(), "the added warning about egg");
        }
        Set<DietTag> diets = EnumSet.noneOf(DietTag.class);
        if (!facts.isEmpty() && notVegetarian.isEmpty()) {
            diets.add(DietTag.VEGETARIAN);
        }
        if (!facts.isEmpty() && notVegan.isEmpty()) {
            diets.add(DietTag.VEGAN);
        }
        return new RecipeAnalysis(
                nutritionService.compute(amounts, 1),
                allergens,
                diets,
                Set.copyOf(facts.keySet()),
                recipe.getLines().stream()
                        .map(line -> facts.get(line.getIngredientId()).name())
                        .distinct()
                        .toList(),
                facts.values().stream()
                        .map(IngredientFacts::dataSource)
                        .filter(source -> !source.isBlank())
                        .collect(Collectors.toCollection(TreeSet::new)),
                withoutGrams,
                names(facts, ingredient -> !ingredient.published()).values().stream()
                        .sorted()
                        .toList(),
                notVegan,
                notVegetarian,
                facts.values().stream()
                        .map(IngredientFacts::changedAt)
                        .max(Comparator.naturalOrder())
                        .orElse(Instant.EPOCH));
    }

    /** How much has to be bought for the whole recipe; empty when the unit has no weight yet. */
    public Optional<BigDecimal> grossGrams(VersionLine line) {
        return ingredientUnits
                .grams(line.getIngredientId(), line.getUnit())
                .map(grams -> grams.multiply(line.getQuantity()));
    }

    private static Map<UUID, String> names(Map<UUID, IngredientFacts> facts, Predicate<IngredientFacts> condition) {
        return facts.values().stream()
                .filter(condition)
                .collect(Collectors.toMap(IngredientFacts::id, IngredientFacts::name));
    }
}
