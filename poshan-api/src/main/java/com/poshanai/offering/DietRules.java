package com.poshanai.offering;

import com.poshanai.catalogue.Allergen;
import com.poshanai.catalogue.DietClass;
import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.IngredientFacts;
import com.poshanai.market.MarketService;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/** What a diet allows, which is not the same everywhere: in India, food with egg is not vegetarian. */
@Service
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public class DietRules {

    private final MarketService marketService;

    public boolean allows(DietTag diet, IngredientFacts ingredient, String market) {
        return switch (diet) {
            case VEGAN -> ingredient.dietClass() == DietClass.VEGAN;
            case VEGETARIAN ->
                ingredient.dietClass() != DietClass.ANIMAL
                        && (marketService.eggsAreVegetarian(market)
                                || !ingredient.allergens().contains(Allergen.EGGS));
        };
    }

    /** Whether a warning about egg, added by hand, already means that a meal is not vegetarian. */
    public boolean eggWarningRulesOutVegetarian(String market) {
        return !marketService.eggsAreVegetarian(market);
    }
}
