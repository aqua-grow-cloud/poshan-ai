import { z } from 'zod'
import { apiRequest } from '@/services/api/client'
import { type Diet, type FoodProfile, foodProfileSchema, ingredientOptionSchema } from '@/services/api/profile'

export type SaveProfile = {
  diet: Diet
  maxCookingMinutes: number | null
  cuisines: string[]
  excludedIngredientIds: string[]
}

export const fetchProfile = (signal?: AbortSignal): Promise<FoodProfile> =>
  apiRequest('/api/v1/me/profile', foodProfileSchema, { signal })

export const saveProfile = (profile: SaveProfile): Promise<FoodProfile> =>
  apiRequest('/api/v1/me/profile', foodProfileSchema, { method: 'PUT', body: profile })

export const searchIngredients = (text: string, signal?: AbortSignal) =>
  apiRequest(`/api/v1/ingredients?q=${encodeURIComponent(text)}`, z.array(ingredientOptionSchema), { signal })

export const fetchCuisines = (signal?: AbortSignal) => apiRequest('/api/v1/cuisines', z.array(z.string()), { signal })
