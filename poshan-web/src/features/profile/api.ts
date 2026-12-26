import { apiRequest } from '@/services/api/client'
import { type Diet, type FoodProfile, foodProfileSchema } from '@/services/api/profile'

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
