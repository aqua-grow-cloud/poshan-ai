package com.poshanai.catalogue.internal;

import com.poshanai.catalogue.Difficulty;
import com.poshanai.catalogue.RecipeKind;
import java.util.List;

/** What an import says about a recipe. */
public record RecipeData(
        String key,
        RecipeKind kind,
        String name,
        String description,
        String cuisine,
        int prepMinutes,
        int cookMinutes,
        Difficulty difficulty,
        int servings,
        String sourceVideoRef,
        List<RecipeLine> lines,
        List<String> steps) {}
