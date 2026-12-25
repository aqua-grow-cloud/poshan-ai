package com.poshanai.offering;

import java.util.UUID;

/** A recipe is unsafe: nothing cooked from any of its versions may reach a customer. */
public record RecipeBlocked(UUID eventId, UUID recipeId, String recipeName, String reason) {}
