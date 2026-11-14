package com.poshanai.mealplanning;

/** Whether the AI can plan, and how many plans the person has left today. */
public record AiPlanningStatusView(boolean available, int remainingToday) {}
