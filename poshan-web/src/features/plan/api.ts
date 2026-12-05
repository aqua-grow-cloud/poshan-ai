import { z } from "zod";
import {
  adaptableRecipeSchema,
  adaptationPreviewSchema,
  type AdaptationChange,
} from "@/services/api/adaptation";
import { apiRequest } from "@/services/api/client";
import { recipeCardSchema } from "@/services/api/catalogue";
import {
  aiStatusSchema,
  type MealPlan,
  type MealSlot,
  mealPlanSchema,
  recommendationSchema,
} from "@/services/api/mealplan";

const base = "/api/v1/me/meal-plan";

/** The week that contains the given day (YYYY-MM-DD), or this week when omitted. */
export const fetchPlan = (
  week: string | undefined,
  signal?: AbortSignal,
): Promise<MealPlan> =>
  apiRequest(week ? `${base}?week=${week}` : base, mealPlanSchema, { signal });

/** The recipes that fit the person's preferences and may go in the given slot. */
export const fetchCandidates = (slot: MealSlot, signal?: AbortSignal) =>
  apiRequest(`${base}/candidates?slot=${slot}`, z.array(recipeCardSchema), {
    signal,
  });

/** What the person could eat next: the next free slot of today unless a day and slot are given. */
export const fetchRecommendations = (signal?: AbortSignal) =>
  apiRequest(`${base}/recommendations`, recommendationSchema, { signal });

export const setEntry = (
  date: string,
  slot: MealSlot,
  recipeId: string,
): Promise<MealPlan> =>
  apiRequest(`${base}/entries`, mealPlanSchema, {
    method: "PUT",
    body: { date, slot, recipeId },
  });

export const removeEntry = (date: string, slot: MealSlot): Promise<MealPlan> =>
  apiRequest(`${base}/entries?date=${date}&slot=${slot}`, mealPlanSchema, {
    method: "DELETE",
  });

export const fetchAiStatus = (signal?: AbortSignal) =>
  apiRequest(`${base}/ai`, aiStatusSchema, { signal });

/** Lets the AI plan the week that contains `week` in the given slots; answers with the whole updated week. */
export const generatePlan = (
  week: string,
  slots: MealSlot[],
): Promise<MealPlan> =>
  apiRequest(`${base}/generate`, mealPlanSchema, {
    method: "POST",
    body: { week, slots },
  });

export const fetchAdaptable = (signal?: AbortSignal) =>
  apiRequest(
    "/api/v1/me/adaptations/candidates",
    z.array(adaptableRecipeSchema),
    { signal },
  );

/** Asks the AI how to adapt a recipe; nothing is saved. Counts as one of the day's AI uses. */
export const proposeAdaptation = (recipeId: string) =>
  apiRequest("/api/v1/me/adaptations/propose", adaptationPreviewSchema, {
    method: "POST",
    body: { recipeId },
  });

/** Saves the proposed changes as the person's own adapted recipe. The server checks them again. */
export const saveAdaptation = (recipeId: string, changes: AdaptationChange[]) =>
  apiRequest("/api/v1/me/adaptations", recipeCardSchema, {
    method: "POST",
    body: {
      recipeId,
      swaps: changes.map((change) => ({
        ingredientId: change.ingredientId,
        replacementIngredientId: change.replacementIngredientId ?? null,
      })),
    },
  });
