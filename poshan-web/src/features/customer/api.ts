import { z } from 'zod'
import { apiCommand, apiRequest } from '@/services/api/client'
import type { Schemas } from '@/services/api/contract'
import { ALLERGEN, type Allergen, CATEGORY, type Category, DIET, type Diet, keysOf, WEEKDAY } from './words'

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
