import { z } from "zod";
import { nutritionSchema, recipeCardSchema } from "./catalogue";
import type { Schemas } from "./contract";

const slot = z.enum(["BREAKFAST", "LUNCH", "DINNER", "SNACK"]);

export const planEntrySchema = z.object({
  slot,
  available: z.boolean(),
  // The API's description only says "optional"; it sends null when the recipe is no longer published.
  recipe: recipeCardSchema.nullish().transform((recipe) => recipe ?? undefined),
}) satisfies z.ZodType<Schemas["PlanEntryView"]>;

export const planDaySchema = z.object({
  date: z.string(),
  entries: z.array(planEntrySchema),
  nutrition: nutritionSchema
    .nullish()
    .transform((nutrition) => nutrition ?? undefined),
}) satisfies z.ZodType<Schemas["PlanDayView"]>;

export const mealPlanSchema = z.object({
  weekStart: z.string(),
  editable: z.boolean(),
  days: z.array(planDaySchema),
}) satisfies z.ZodType<Schemas["MealPlanView"]>;

export type MealSlot = z.infer<typeof slot>;
export type PlanEntry = z.infer<typeof planEntrySchema>;
export type PlanDay = z.infer<typeof planDaySchema>;
export type MealPlan = z.infer<typeof mealPlanSchema>;

export const aiStatusSchema = z.object({
  available: z.boolean(),
  remainingToday: z.number(),
}) satisfies z.ZodType<Schemas["AiPlanningStatusView"]>;

export type AiStatus = z.infer<typeof aiStatusSchema>;

export const recommendationSchema = z.object({
  date: z.string(),
  slot,
  slotFilled: z.boolean(),
  picks: z.array(
    z.object({ recipe: recipeCardSchema, reasons: z.array(z.string()) }),
  ),
}) satisfies z.ZodType<Schemas["MealRecommendationView"]>;

export type Recommendation = z.infer<typeof recommendationSchema>;
