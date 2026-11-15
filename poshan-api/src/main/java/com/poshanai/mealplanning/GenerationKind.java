package com.poshanai.mealplanning;

/** What an AI request was for: planning a week, or proposing changes to a recipe. Both count toward the daily limit. */
public enum GenerationKind {
    PLAN,
    ADAPTATION
}
