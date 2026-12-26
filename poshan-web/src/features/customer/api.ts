import { z } from 'zod'
import { apiCommand, apiRequest } from '@/services/api/client'
import type { Schemas } from '@/services/api/contract'
import { ingredientOptionSchema } from '@/services/api/profile'
import { ALLERGEN, type Allergen, CATEGORY, type Category, DIET, type Diet, GOAL, keysOf, WEEKDAY } from './words'

const category = z.enum(keysOf(CATEGORY))
const weekday = z.enum(keysOf(WEEKDAY))
const diet = z.enum(keysOf(DIET))
const nutrient = z.enum(['KCAL', 'PROTEIN', 'CARBS', 'FAT', 'FIBRE'])

const nutrientsSchema = z.object({
  kcal: z.number().nullish(),
  proteinG: z.number().nullish(),
  carbsG: z.number().nullish(),
  fatG: z.number().nullish(),
  fibreG: z.number().nullish(),
}) satisfies z.ZodType<Schemas['Nutrients']>

const nutritionistSchema = z.object({ organisationId: z.string(), name: z.string(), title: z.string().nullish() })

export const mealSchema = z.object({
  mealId: z.string(),
  name: z.string(),
  description: z.string(),
  category,
  cuisine: z.string(),
  portionG: z.number(),
  priceCents: z.number(),
  nutrition: nutrientsSchema.nullish(),
  allergens: z.array(z.enum(keysOf(ALLERGEN))),
  diets: z.array(diet),
  ingredients: z.array(z.string()),
  sourceAuthor: z.string().nullish(),
  nutritionist: nutritionistSchema,
})
export type Meal = z.infer<typeof mealSchema>

const planSchema = z.object({
  planId: z.string(),
  name: z.string(),
  goal: z.string(),
  description: z.string(),
  diet: diet.nullish(),
  categories: z.array(category),
  firstWeek: z.string(),
  nutritionist: nutritionistSchema,
  weeklyPriceCents: z.number(),
  slots: z.array(z.object({ week: z.number(), weekday, category, option: z.number(), mealId: z.string() })),
  meals: z.array(mealSchema),
  dailyNutrition: z.array(
    z.object({ week: z.number(), weekday, total: nutrientsSchema, missing: z.array(nutrient) }),
  ),
})
export type Plan = z.infer<typeof planSchema>

const coverageSchema = z.object({ postcode: z.string(), covered: z.boolean() })

export type MealFilters = {
  text: string
  category: Category | ''
  diet: Diet | ''
  without: Allergen[]
  maxKcal: string
}

const query = (values: Record<string, string>) =>
  new URLSearchParams(Object.entries(values).filter(([, value]) => value !== '')).toString()

export const fetchCoverage = (postcode: string, signal?: AbortSignal) =>
  apiRequest(`/api/v1/coverage?${query({ postcode })}`, coverageSchema, { signal })

export const askToBeTold = (postcode: string) =>
  apiCommand('/api/v1/coverage/requests', { method: 'POST', body: { postcode } })

export const fetchPlans = (postcode: string, signal?: AbortSignal) =>
  apiRequest(`/api/v1/menu/plans?${query({ postcode })}`, z.array(planSchema), { signal })

export const fetchPlan = (planId: string, signal?: AbortSignal) =>
  apiRequest(`/api/v1/menu/plans/${encodeURIComponent(planId)}`, planSchema, { signal })

export const fetchMeals = ({ without, ...filters }: MealFilters, signal?: AbortSignal) => {
  const params = new URLSearchParams(query(filters))
  without.forEach((allergen) => params.append('without', allergen))
  return apiRequest(
    `/api/v1/menu/meals?${params}`,
    z.object({ meals: z.array(mealSchema), removedMost: z.string().nullish() }),
    { signal },
  )
}

export const fetchMeal = (mealId: string, signal?: AbortSignal) =>
  apiRequest(`/api/v1/menu/meals/${encodeURIComponent(mealId)}`, mealSchema, { signal })

/* ---------- Joining ---------- */

export const fetchTermsVersion = async (signal?: AbortSignal) =>
  (await apiRequest('/api/v1/registration/terms', z.object({ customerTermsVersion: z.string() }), { signal }))
    .customerTermsVersion

export const signUp = (form: Schemas['RegisterRequest']) =>
  apiCommand('/api/v1/registration', { method: 'POST', body: form })

export const confirmEmail = (token: string) =>
  apiCommand('/api/v1/registration/verify', { method: 'POST', body: { token } })

export const sendConfirmationAgain = () => apiCommand('/api/v1/me/email-verification', { method: 'POST' })

export const declareNoAllergy = (textVersion: string) =>
  apiCommand('/api/v1/me/consents/no-allergy-declaration', { method: 'POST', body: { textVersion } })

const wishesSchema = z.object({
  diet: diet.nullish(),
  excludedIngredients: z.array(ingredientOptionSchema),
  cuisines: z.array(z.string()),
  goals: z.array(z.enum(keysOf(GOAL))),
  noAllergyConfirmed: z.boolean(),
  saved: z.boolean(),
}) satisfies z.ZodType<Schemas['DietaryProfile']>
export type Wishes = z.infer<typeof wishesSchema>
export const wishesKey = ['dietary-profile'] as const

export const fetchWishes = (signal?: AbortSignal) => apiRequest('/api/v1/me/dietary-profile', wishesSchema, { signal })

export const saveWishes = (wishes: Schemas['DietaryProfileRequest']) =>
  apiRequest('/api/v1/me/dietary-profile', wishesSchema, { method: 'PUT', body: wishes })

const addressSchema = z.object({
  recipientName: z.string(),
  street: z.string(),
  houseNumber: z.string(),
  postcode: z.string(),
  city: z.string(),
  phone: z.string(),
  instructions: z.string(),
  unattendedAllowed: z.boolean(),
  verified: z.boolean(),
  covered: z.boolean(),
  validFromWeek: z.string(),
}) satisfies z.ZodType<Schemas['AddressView']>
export type Address = z.infer<typeof addressSchema>
export const addressesKey = ['addresses'] as const

/** The address in use, then the one that takes over later, if there is one. */
export const fetchAddresses = (signal?: AbortSignal) =>
  apiRequest('/api/v1/me/addresses', z.array(addressSchema), { signal })

export const saveAddress = (address: Schemas['AddressRequest']) =>
  apiRequest('/api/v1/me/addresses', addressSchema, { method: 'PUT', body: address })
