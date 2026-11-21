package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.DietTag;
import com.poshanai.catalogue.ReviewStatus;
import com.poshanai.platform.BusinessRuleViolationException;
import java.util.Collection;
import java.util.List;
import java.util.Set;
import org.springframework.stereotype.Component;

/** What must hold before a recipe is shown to families, and the diet tags it then carries. */
@Component
public class RecipePublicationPolicy {

    /** @return the diet tags to store with the published recipe */
    public Set<DietTag> checkAndDeriveTags(Recipe recipe, Collection<Ingredient> ingredients) {
        List<String> blockers = ingredients.stream()
                .filter(ingredient -> ingredient.getStatus() != ReviewStatus.PUBLISHED)
                .map(ingredient -> "'" + ingredient.getName() + "' is " + ingredient.getStatus())
                .sorted()
                .toList();
        if (!blockers.isEmpty()) {
            throw new BusinessRuleViolationException(
                    "Publish the ingredients first: " + String.join(", ", blockers) + ".");
        }
        if (recipe.getLines().isEmpty()
                || recipe.getKind().needsSteps() && recipe.getSteps().isEmpty()) {
            throw new BusinessRuleViolationException("A recipe needs ingredients and steps before it is published.");
        }
        return DietTags.deriveFrom(
                ingredients.stream().map(Ingredient::getDietClass).toList());
    }
}
