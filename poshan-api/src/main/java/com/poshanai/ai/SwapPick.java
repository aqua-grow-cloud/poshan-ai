package com.poshanai.ai;

import java.util.UUID;

/** The AI's choice for one conflicting ingredient: use this one instead, or (when null) leave it out. */
public record SwapPick(UUID ingredientId, UUID replacementId) {}
