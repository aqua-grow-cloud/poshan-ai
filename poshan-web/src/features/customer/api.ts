import { z } from 'zod'
import { apiCommand, apiRequest } from '@/services/api/client'
import type { Schemas } from '@/services/api/contract'
import { ingredientOptionSchema } from '@/services/api/profile'
import { ALLERGEN, type Allergen, CATEGORY, type Category, DIET, type Diet, GOAL, keysOf, MEAL_STATUS, REASON, WEEKDAY, WINDOW } from '@/components/words/words'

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
  market: z.string(),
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
  market: z.string(),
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

const coverageSchema = z.object({ market: z.string(), postcode: z.string(), covered: z.boolean() })

export type MealFilters = {
  text: string
  category: Category | ''
  diet: Diet | ''
  without: Allergen[]
  maxKcal: string
}

const query = (values: Record<string, string>) =>
  new URLSearchParams(Object.entries(values).filter(([, value]) => value !== '')).toString()

export const fetchCoverage = (market: string, postcode: string, signal?: AbortSignal) =>
  apiRequest(`/api/v1/coverage?${query({ market, postcode })}`, coverageSchema, { signal })

export const askToBeTold = (market: string, postcode: string) =>
  apiCommand('/api/v1/coverage/requests', { method: 'POST', body: { market, postcode } })

export const fetchPlans = (market: string, postcode: string, signal?: AbortSignal) =>
  apiRequest(`/api/v1/menu/plans?${query({ market, postcode })}`, z.array(planSchema), { signal })

export const fetchPlan = (planId: string, signal?: AbortSignal) =>
  apiRequest(`/api/v1/menu/plans/${encodeURIComponent(planId)}`, planSchema, { signal })

export const fetchMeals = (market: string, { without, ...filters }: MealFilters, signal?: AbortSignal) => {
  const params = new URLSearchParams(query({ market, ...filters }))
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
  market: z.string(),
  recipientName: z.string(),
  street: z.string(),
  houseNumber: z.string(),
  postcode: z.string(),
  city: z.string(),
  region: z.string().nullish(),
  lines: z.array(z.string()),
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

/* ---------- Subscribing and paying ---------- */

const window = z.enum(keysOf(WINDOW))
const reason = z.enum(keysOf(REASON))
const taxPart = z.object({ taxPercent: z.number(), grossCents: z.number(), taxCents: z.number() })
const invoiceTax = taxPart.extend({
  shares: z.array(z.object({ name: z.string(), percent: z.number(), cents: z.number() })),
})

const previewSchema = z.object({
  planName: z.string(),
  startWeek: z.string(),
  cells: z.array(
    z.object({
      date: z.string(),
      category,
      window: window.nullish(),
      meal: mealSchema.nullish(),
      leftOut: z.boolean(),
      problem: reason.nullish(),
      swaps: z.array(mealSchema),
    }),
  ),
  mealsCents: z.number(),
  deliveries: z.number(),
  deliveryFeeCents: z.number(),
  totalCents: z.number(),
  taxes: z.array(taxPart),
  cancelBy: z.string(),
  blockers: z.array(z.string()),
  payable: z.boolean(),
})
export type Preview = z.infer<typeof previewSchema>
export type Order = Schemas['CheckoutRequest']

const subscriptionSchema = z.object({
  id: z.string(),
  market: z.string(),
  contractNo: z.string(),
  planId: z.string(),
  planName: z.string(),
  status: z.enum(['PENDING_PAYMENT', 'ACTIVE', 'PAUSED', 'PAST_DUE', 'CANCELLING', 'ENDED']),
  categories: z.array(category),
  days: z.array(weekday),
  windows: z.array(window),
  portions: z.number(),
  startWeek: z.string(),
  endWeek: z.string().nullish(),
  pauseFrom: z.string().nullish(),
  pauseUntil: z.string().nullish(),
  nextChargedWeek: z.string().nullish(),
  nextChargeAt: z.string().nullish(),
  payment: z
    .object({
      status: z.enum(['NEW', 'IN_PROGRESS', 'ACTION_REQUIRED', 'DECLINED', 'CLOSING', 'SUCCEEDED', 'CLOSED']),
      actionUrl: z.string().nullish(),
    })
    .nullish(),
})
export type Subscription = z.infer<typeof subscriptionSchema>

const SUBSCRIPTIONS = '/api/v1/me/subscriptions'
export const subscriptionsKey = ['subscriptions'] as const
export const startWeeksKey = ['start-weeks'] as const

export const fetchSubscriptions = (signal?: AbortSignal) =>
  apiRequest(SUBSCRIPTIONS, z.array(subscriptionSchema), { signal })

/** The Mondays that are not fixed yet, earliest first; none without an address in one of our areas. */
export const fetchStartWeeks = (signal?: AbortSignal) =>
  apiRequest(`${SUBSCRIPTIONS}/start-weeks`, z.array(z.string()), { signal })

export const previewOrder = (order: Order, signal?: AbortSignal) =>
  apiRequest(`${SUBSCRIPTIONS}/preview`, previewSchema, { method: 'POST', body: order, signal })

export const subscribe = (request: Schemas['SubscribeRequest']) =>
  apiRequest(SUBSCRIPTIONS, subscriptionSchema, { method: 'POST', body: request })

/** @param paymentMethod another card, or null to ask again how the payment went */
export const payOpenWeek = (subscriptionId: string, paymentMethod: string | null) =>
  apiRequest(`${SUBSCRIPTIONS}/${subscriptionId}/payment`, subscriptionSchema, {
    method: 'POST',
    body: { paymentMethod },
  })

/* ---------- The week ---------- */

const mealStatus = z.enum(keysOf(MEAL_STATUS))
const weekMealSchema = z.object({
  id: z.string(),
  date: z.string(),
  category,
  portionNo: z.number(),
  status: mealStatus,
  reason: reason.nullish(),
  name: z.string(),
  priceCents: z.number(),
  window: window.nullish(),
  expectedFrom: z.string().nullish(),
  expectedUntil: z.string().nullish(),
  deliveredAt: z.string().nullish(),
  kitchen: z.string().nullish(),
  courier: z.string().nullish(),
  driver: z.string().nullish(),
  expectedAt: z.string().nullish(),
  handoverCode: z.string().nullish(),
  changed: z.boolean(),
  details: mealSchema.nullish(),
})
export type WeekMeal = z.infer<typeof weekMealSchema>

const weekSchema = z.object({
  week: z.string(),
  market: z.string(),
  status: z.enum(['OPEN', 'LOCKED', 'PAID', 'UNPAID', 'CANCELLED']),
  paid: z.boolean(),
  changeable: z.boolean(),
  lockAt: z.string(),
  chargeAt: z.string().nullish(),
  deliveryFeeCents: z.number(),
  totalCents: z.number(),
  meals: z.array(weekMealSchema),
})
export type Week = z.infer<typeof weekSchema>

const problemReportSchema = z.object({
  customerMealId: z.string(),
  status: z.enum(['OPEN', 'DECIDED']),
  refundPercent: z.number().nullish(),
  answer: z.string().nullish(),
})
export type ProblemReport = z.infer<typeof problemReportSchema>

export const weekKey = ['week'] as const
export const problemsKey = ['meal-problems'] as const
const mealPath = (mealId: string) => `/api/v1/me/meals/${mealId}`

export const fetchWeek = (monday: string, signal?: AbortSignal) =>
  apiRequest(`/api/v1/me/weeks/${encodeURIComponent(monday)}`, z.array(weekSchema), { signal })

export const skipMeal = (mealId: string) => apiCommand(`${mealPath(mealId)}/skip`, { method: 'POST' })
export const takeBackSkip = (mealId: string) => apiCommand(`${mealPath(mealId)}/skip`, { method: 'DELETE' })
export const skipDay = (mealId: string) => apiCommand(`${mealPath(mealId)}/skip-day`, { method: 'POST' })
export const swapMeal = (mealId: string, wanted: string) =>
  apiCommand(`${mealPath(mealId)}/swap`, { method: 'POST', body: { mealId: wanted } })

export const fetchSwaps = (mealId: string, signal?: AbortSignal) =>
  apiRequest(`${mealPath(mealId)}/swaps`, z.array(mealSchema), { signal })

export const fetchProblems = (signal?: AbortSignal) =>
  apiRequest('/api/v1/me/meal-problems', z.array(problemReportSchema), { signal })

/** In the body, not in the address: what somebody writes here can be private. */
export function reportProblem(mealId: string, description: string, photo: File | null) {
  const body = new FormData()
  body.set('description', description)
  if (photo) {
    body.set('file', photo)
  }
  return apiCommand(`${mealPath(mealId)}/problem`, { method: 'POST', body })
}

/* ---------- Managing ---------- */

export const pauseSubscription = (subscriptionId: string, from: string, until: string) =>
  apiCommand(`${SUBSCRIPTIONS}/${subscriptionId}/pause`, { method: 'PUT', body: { from, until } })
export const endPause = (subscriptionId: string) =>
  apiCommand(`${SUBSCRIPTIONS}/${subscriptionId}/pause`, { method: 'DELETE' })
export const cancelSubscription = (subscriptionId: string) =>
  apiCommand(`${SUBSCRIPTIONS}/${subscriptionId}/cancellation`, { method: 'POST' })

const invoiceSchema = z.object({
  id: z.string(),
  market: z.string(),
  number: z.string(),
  kind: z.enum(['INVOICE', 'CREDIT_NOTE']),
  issuedAt: z.string(),
  seller: z.string(),
  recipient: z.string(),
  place: z.string().nullish(),
  serviceCode: z.string().nullish(),
  note: z.string().nullish(),
  corrects: z
    .object({ number: z.string(), issuedAt: z.string() })
    .nullish()
    .transform((invoice) => invoice ?? undefined),
  lines: z.array(z.object({ description: z.string(), amountCents: z.number(), taxPercent: z.number() })),
  taxes: z.array(invoiceTax),
  totalCents: z.number(),
}) satisfies z.ZodType<Schemas['InvoiceView']>
export type Invoice = z.infer<typeof invoiceSchema>
export const invoicesKey = ['invoices'] as const
export const fetchInvoices = (signal?: AbortSignal) =>
  apiRequest('/api/v1/me/invoices', z.array(invoiceSchema), { signal })

export const reportAllergy = () => apiCommand('/api/v1/me/allergy-report', { method: 'POST' })

const receiptSchema = z.object({
  id: z.string(),
  name: z.string(),
  contractNo: z.string(),
  receivedAt: z.string(),
  status: z.enum(['APPLIED', 'IN_CHECK', 'REFUSED']),
  endWeek: z.string().nullish(),
})
export type Receipt = z.infer<typeof receiptSchema>
export const cancelContract = (request: Schemas['CancellationRequest']) =>
  apiRequest('/api/v1/cancellations', receiptSchema, { method: 'POST', body: request })
export const fetchReceipt = (id: string, signal?: AbortSignal) =>
  apiRequest(`/api/v1/cancellations/${encodeURIComponent(id)}`, receiptSchema, { signal })
