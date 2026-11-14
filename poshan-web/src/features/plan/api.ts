import { z } from 'zod'
import { apiRequest } from '@/services/api/client'
import { recipeCardSchema } from '@/services/api/catalogue'
import { aiStatusSchema, type MealPlan, type MealSlot, mealPlanSchema } from '@/services/api/mealplan'

const base = '/api/v1/me/meal-plan'

/** The week that contains the given day (YYYY-MM-DD), or this week when omitted. */
export const fetchPlan = (week: string | undefined, signal?: AbortSignal): Promise<MealPlan> =>
  apiRequest(week ? `${base}?week=${week}` : base, mealPlanSchema, { signal })

export const fetchCandidates = (signal?: AbortSignal) =>
  apiRequest(`${base}/candidates`, z.array(recipeCardSchema), { signal })

export const setEntry = (date: string, slot: MealSlot, recipeId: string): Promise<MealPlan> =>
  apiRequest(`${base}/entries`, mealPlanSchema, { method: 'PUT', body: { date, slot, recipeId } })

export const removeEntry = (date: string, slot: MealSlot): Promise<MealPlan> =>
  apiRequest(`${base}/entries?date=${date}&slot=${slot}`, mealPlanSchema, { method: 'DELETE' })

export const fetchAiStatus = (signal?: AbortSignal) => apiRequest(`${base}/ai`, aiStatusSchema, { signal })

/** Lets the AI plan the week that contains `week` in the given slots; answers with the whole updated week. */
export const generatePlan = (week: string, slots: MealSlot[]): Promise<MealPlan> =>
  apiRequest(`${base}/generate`, mealPlanSchema, { method: 'POST', body: { week, slots } })
