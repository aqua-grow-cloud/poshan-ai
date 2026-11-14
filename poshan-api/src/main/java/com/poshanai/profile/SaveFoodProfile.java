package com.poshanai.profile;

import java.util.List;
import java.util.UUID;

/** What a person sends to replace their preferences. */
public record SaveFoodProfile(
        Diet diet, Integer maxCookingMinutes, List<String> cuisines, List<UUID> excludedIngredientIds) {}
