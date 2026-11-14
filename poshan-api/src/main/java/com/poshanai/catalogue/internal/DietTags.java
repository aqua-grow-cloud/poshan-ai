package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.DietClass;
import com.poshanai.catalogue.DietTag;
import java.util.Collection;
import java.util.EnumSet;
import java.util.Set;

/** Works out a recipe's diet tags from its ingredients: the most restrictive ingredient decides. */
public final class DietTags {

    private DietTags() {}

    public static Set<DietTag> deriveFrom(Collection<DietClass> ingredientClasses) {
        Set<DietTag> tags = EnumSet.noneOf(DietTag.class);
        if (ingredientClasses.isEmpty() || ingredientClasses.contains(DietClass.ANIMAL)) {
            return tags;
        }
        tags.add(DietTag.VEGETARIAN);
        if (!ingredientClasses.contains(DietClass.VEGETARIAN)) {
            tags.add(DietTag.VEGAN);
        }
        return tags;
    }
}
