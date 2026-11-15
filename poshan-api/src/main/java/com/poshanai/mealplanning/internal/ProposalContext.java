package com.poshanai.mealplanning.internal;

import com.poshanai.catalogue.AdaptationInputs;
import com.poshanai.catalogue.RecipeCriteria;
import java.util.UUID;

/** What one request for changes to a recipe is about, decided before the AI is asked. */
public record ProposalContext(UUID familyGroupId, RecipeCriteria criteria, AdaptationInputs inputs) {}
