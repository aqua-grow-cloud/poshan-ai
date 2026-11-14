package com.poshanai.ai;

import java.time.LocalDate;
import java.util.UUID;

/** The AI's choice of one recipe for one slot on one day. */
public record PlanPick(LocalDate date, String slot, UUID recipeId) {}
