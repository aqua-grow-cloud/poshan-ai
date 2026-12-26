import { z } from 'zod'
import { ALLERGEN, CATEGORY, DIET, keysOf, WEEKDAY } from '@/components/words/words'
import { apiCommand, apiRequest } from '@/services/api/client'
import type { Schemas } from '@/services/api/contract'
import { organisationTypeSchema } from '@/services/api/work'
import { PARAMETER } from './parameters'

const category = z.enum(keysOf(CATEGORY))
const operator = '/api/v1/operator'
const id = encodeURIComponent

// Areas
const areaSchema = z.object({
  id: z.string(),
  market: z.string(),
  name: z.string(),
  timeZone: z.string(),
  status: z.enum(['PREPARING', 'OPEN', 'CLOSED']),
  postcodes: z.array(z.string()),
}) satisfies z.ZodType<Schemas['AreaView']>
export type Area = z.infer<typeof areaSchema>
export const areasKey = ['staff', 'areas'] as const
export const fetchAreas = (signal?: AbortSignal) => apiRequest(`${operator}/areas`, z.array(areaSchema), { signal })
export const fetchDemand = (signal?: AbortSignal) =>
  apiRequest(`${operator}/areas/demand`, z.array(z.object({ market: z.string(), postcode: z.string(), requests: z.number() })), { signal })
export const fetchReadiness = (areaId: string, signal?: AbortSignal) =>
  apiRequest(`${operator}/areas/${id(areaId)}/readiness`, z.object({ ready: z.boolean(), missing: z.array(z.string()) }), {
    signal,
  })
export const createArea = (body: Schemas['CreateAreaRequest']) =>
  apiCommand(`${operator}/areas`, { method: 'POST', body })
export const savePostcodes = (areaId: string, postcodes: string[]) =>
  apiCommand(`${operator}/areas/${id(areaId)}/postcodes`, { method: 'PUT', body: { postcodes } })
export const switchArea = (areaId: string, action: 'open' | 'close') =>
  apiCommand(`${operator}/areas/${id(areaId)}/${action}`, { method: 'POST' })

// Content review
export const contentKindSchema = z.enum(['RECIPE', 'PLAN', 'REFERENCE'])
export type ContentKind = z.infer<typeof contentKindSchema>
const authorSchema = z.object({ organisationId: z.string(), name: z.string(), title: z.string().nullish() })
const itemSchema = z.object({
  kind: contentKindSchema,
  id: z.string(),
  title: z.string(),
  author: authorSchema,
  submittedAt: z.string(),
  overdue: z.boolean(),
}) satisfies z.ZodType<Schemas['ReviewItemView']>
export type ReviewItem = z.infer<typeof itemSchema>
const number = z.number().nullish()
const nutrientsSchema = z.object({ kcal: number, proteinG: number, carbsG: number, fatG: number, fibreG: number })
const words = z.string().nullish()
const recipeSchema = z.object({
  id: z.string(),
  versionNo: z.number(),
  licenceFilePresent: z.boolean(),
  nutritionPerServing: nutrientsSchema,
  nutritionSources: z.array(z.string()),
  allergens: z.array(z.enum(keysOf(ALLERGEN))),
  diets: z.array(z.enum(keysOf(DIET))),
  problems: z.array(z.string()),
  claims: z.array(z.string()),
  content: z.object({
    description: z.string(),
    category,
    cuisine: z.string(),
    prepMinutes: z.number(),
    cookMinutes: z.number(),
    servings: z.number(),
    servingSizeG: z.number(),
    forSale: z.boolean(),
    lines: z.array(
      z.object({
        ingredientId: z.string(),
        quantity: z.number(),
        unit: z.string(),
        lossPercent: z.number(),
        note: words,
      }),
    ),
    steps: z.array(z.string()),
    storage: words,
    maxStorageCelsius: number,
    minCoreCelsius: number,
    shelfLifeDays: number,
    reheating: words,
    mediaUrl: words,
    source: z.object({
      type: z.enum(['ORIGINAL_WORK', 'LICENSED', 'PUBLIC_DOMAIN', 'ADAPTATION']).or(z.string()),
      title: words,
      author: words,
      link: words,
      licence: words,
      licenceUntil: words,
      licenceUnlimited: z.boolean(),
      commercialRights: z.boolean(),
    }),
  }),
})
export type ReviewRecipe = z.infer<typeof recipeSchema>
const planSchema = z.object({
  id: z.string(),
  versionNo: z.number(),
  problems: z.array(z.string()),
  claims: z.array(z.string()),
  content: z.object({
    goal: z.string(),
    description: z.string(),
    weeks: z.number(),
    categories: z.array(category),
    slots: z.array(
      z.object({
        week: z.number(),
        weekday: z.enum(keysOf(WEEKDAY)),
        category,
        option: z.number(),
        mealId: z.string(),
      }),
    ),
  }),
})
export type ReviewPlan = z.infer<typeof planSchema>
const sheetSchema = z.object({
  kind: contentKindSchema,
  id: z.string(),
  title: z.string(),
  author: authorSchema,
  recipe: recipeSchema.nullish(),
  plan: planSchema.nullish(),
  reference: z.object({ creator: z.string(), link: z.string(), description: z.string() }).nullish(),
  names: z.record(z.string(), z.string()),
})
export type ReviewSheet = z.infer<typeof sheetSchema>
export const contentKey = ['staff', 'content'] as const
export async function fetchContent(signal?: AbortSignal) {
  const [queue, changed] = await Promise.all([
    apiRequest(`${operator}/content/queue`, z.array(itemSchema), { signal }),
    apiRequest(`${operator}/content/changed-since-review`, z.array(itemSchema), { signal }),
  ])
  return { queue, changed }
}
export const fetchSheet = (kind: ContentKind, itemId: string, signal?: AbortSignal) =>
  apiRequest(`${operator}/content/${kind}/${id(itemId)}`, sheetSchema, { signal })
export const licencePath = (versionId: string) => `${operator}/recipe-versions/${id(versionId)}/licence`
export const review = (kind: ContentKind, itemId: string, body: Schemas['ReviewRequest']) =>
  apiCommand(`${operator}/content/${kind}/${id(itemId)}/review`, { method: 'POST', body })

// Meals and prices
const mealSchema = z.object({
  mealId: z.string(),
  market: z.string(),
  name: z.string(),
  category,
  portionG: z.number(),
  packaging: z.string(),
  useByDays: z.number(),
  priceCents: z.number(),
  taxPercent: z.number(),
  active: z.boolean(),
  kitchenIds: z.array(z.string()),
  problems: z.array(z.string()),
  nutritionist: authorSchema,
})
export type OfferedMeal = z.infer<typeof mealSchema>
const sellableSchema = z.object({
  recipeId: z.string(),
  name: z.string(),
  category,
  servingSizeG: z.number(),
  markets: z.array(z.string()),
  nutritionist: authorSchema,
}) satisfies z.ZodType<Schemas['SellableRecipeView']>
export type SellableRecipe = z.infer<typeof sellableSchema>
export type KitchenChoice = { id: string; name: string; market: string }
const approvedSchema = z.object({ organisationName: z.string(), market: z.string(), kitchenId: words, kitchenName: words })
export const mealsKey = ['staff', 'meals'] as const
export async function fetchMeals(signal?: AbortSignal) {
  const [meals, recipes, approved] = await Promise.all([
    apiRequest(`${operator}/meals`, z.array(mealSchema), { signal }),
    apiRequest(`${operator}/meals/recipes`, z.array(sellableSchema), { signal }),
    apiRequest(`${operator}/verifications?status=APPROVED`, z.array(approvedSchema), { signal }),
  ])
  const kitchens: KitchenChoice[] = approved.flatMap((item) =>
    item.kitchenId ? [{ id: item.kitchenId, name: `${item.organisationName}: ${item.kitchenName ?? ''}`, market: item.market }] : [],
  )
  return { meals, recipes, kitchens }
}
export type MealValues = Schemas['MealInput']
export const createMeal = (body: Schemas['CreateMealRequest']) =>
  apiCommand(`${operator}/meals`, { method: 'POST', body })
export const changeMeal = (mealId: string, body: MealValues) =>
  apiCommand(`${operator}/meals/${id(mealId)}`, { method: 'PUT', body })
export const activateMeal = (mealId: string, active: boolean) =>
  apiCommand(`${operator}/meals/${id(mealId)}/activation`, { method: 'POST', body: { active } })

// What partners are paid
const partnerSchema = z.object({ id: z.string(), market: z.string(), type: organisationTypeSchema, name: z.string() })
export type Partner = z.infer<typeof partnerSchema>
const rateSchema = z.object({
  kind: z.enum(['PORTION_COOKED', 'BOX_DELIVERED', 'PORTION_CONTENT']),
  amountCents: z.number(),
  validFrom: z.string(),
}) satisfies z.ZodType<Schemas['PartnerRateView']>
export type RateKind = z.infer<typeof rateSchema>['kind']
const partnersKey = ['staff', 'partners'] as const
export const partners = {
  queryKey: partnersKey,
  queryFn: ({ signal }: { signal: AbortSignal }) =>
    apiRequest(`${operator}/organisations`, z.array(partnerSchema), { signal }),
}
export const ratesKey = (organisationId: string) => ['staff', 'rates', organisationId] as const
export const fetchRates = (organisationId: string, signal?: AbortSignal) =>
  apiRequest(`${operator}/organisations/${id(organisationId)}/rates`, z.array(rateSchema), { signal })
export const setRate = (organisationId: string, body: z.infer<typeof rateSchema>) =>
  apiCommand(`${operator}/organisations/${id(organisationId)}/rates`, { method: 'POST', body })

// Settings
export const parameterSchema = z.enum(keysOf(PARAMETER))
const settingSchema = z.object({
  parameter: parameterSchema,
  /** Whether the value is money, in hundredths of the market's currency. */
  amount: z.boolean(),
  values: z.array(z.object({ market: z.string(), defaultValue: z.string(), currentValue: z.string() })),
}) satisfies z.ZodType<Schemas['ParameterView']>
export type Setting = z.infer<typeof settingSchema>
const changeSchema = z.object({
  id: z.string(),
  parameter: parameterSchema,
  market: words,
  areaId: words,
  previousValue: z.string(),
  value: z.string(),
  effectiveFrom: z.string(),
  proposedBy: z.string(),
})
export type SettingChange = z.infer<typeof changeSchema>
export const settingsKey = ['staff', 'settings'] as const
export async function fetchSettings(signal?: AbortSignal) {
  const [settings, changes, areas] = await Promise.all([
    apiRequest(`${operator}/parameters`, z.array(settingSchema), { signal }),
    apiRequest(`${operator}/parameters/changes`, z.array(changeSchema), { signal }),
    fetchAreas(signal),
  ])
  return { settings, changes, areas }
}
export const proposeChange = (body: Schemas['ProposeParameterRequest']) =>
  apiCommand(`${operator}/parameters/changes`, { method: 'POST', body })
export const decideChange = (changeId: string, approve: boolean) =>
  apiCommand(`${operator}/parameters/changes/${id(changeId)}/decision`, { method: 'POST', body: { approve } })
