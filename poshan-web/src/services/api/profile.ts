import { z } from 'zod'
import { apiRequest } from './client'
import type { Schemas } from './contract'

export const ingredientOptionSchema = z.object({
  id: z.string(),
  name: z.string(),
}) satisfies z.ZodType<Schemas['IngredientOptionView']>

export const foodProfileSchema = z.object({
  diet: z.enum(['ANY', 'VEGETARIAN', 'VEGAN']),
  maxCookingMinutes: z.number().nullish(),
  cuisines: z.array(z.string()),
  excludedIngredients: z.array(ingredientOptionSchema),
}) satisfies z.ZodType<Schemas['FoodProfileView']>

export type IngredientOption = z.infer<typeof ingredientOptionSchema>
export type FoodProfile = z.infer<typeof foodProfileSchema>
export type Diet = FoodProfile['diet']

export const searchIngredients = (text: string, signal?: AbortSignal) =>
  apiRequest(`/api/v1/ingredients?q=${encodeURIComponent(text)}`, z.array(ingredientOptionSchema), { signal })

export const fetchCuisines = (signal?: AbortSignal) => apiRequest('/api/v1/cuisines', z.array(z.string()), { signal })
