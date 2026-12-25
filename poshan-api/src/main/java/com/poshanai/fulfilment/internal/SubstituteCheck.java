package com.poshanai.fulfilment.internal;

import com.poshanai.catalogue.DietClass;
import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.IngredientFacts;
import com.poshanai.customer.DietaryProfile;
import com.poshanai.customer.DietaryProfileService;
import java.util.Optional;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/** Who must not get a meal once an ingredient is replaced (BR-14, BR-15). */
@Component
@RequiredArgsConstructor
public class SubstituteCheck {

    private final DietaryProfileService dietaryProfileService;

    /** Why this customer cannot have it; empty when they can. */
    public Optional<String> conflict(UUID userId, IngredientFacts substitute) {
        DietaryProfile wishes = dietaryProfileService.of(userId);
        if (wishes.excludedIds().contains(substitute.id())) {
            return Optional.of("Excludes " + substitute.name());
        }
        boolean fits = wishes.diet() == null
                || substitute.dietClass() == DietClass.VEGAN
                || (wishes.diet() == DietTag.VEGETARIAN && substitute.dietClass() != DietClass.ANIMAL);
        return fits ? Optional.empty() : Optional.of("Eats " + wishes.diet());
    }
}
