import { HttpResponse, http } from 'msw'
import type { Schemas } from '@/services/api/contract'
import { server } from './server'

/** Answers a GET (or another method) of the API with JSON. */
export function answers(path: string, body: object | null, method: 'get' | 'post' | 'put' | 'delete' = 'get', status = 200) {
  server.use(
    http[method](`*/api/v1${path}`, () =>
      body === null ? new HttpResponse(null, { status: 204 }) : HttpResponse.json(body, { status }),
    ),
  )
}

const nutritionist = { organisationId: 'n1', name: 'Sample Nutrition', title: 'Dietitian' }

export function meal(changes: Partial<Schemas['MealOffer']> = {}): Schemas['MealOffer'] {
  return {
    mealId: 'dal',
    recipeId: 'r-dal',
    recipeVersionId: 'v-dal',
    market: 'DE',
    name: 'Lentils with rice',
    description: 'A plain dish.',
    category: 'LUNCH',
    cuisine: 'South Indian',
    portionG: 300,
    packaging: 'Reusable bowl',
    useByDays: 2,
    priceCents: 890,
    taxPercent: 7,
    active: true,
    kitchenIds: ['k1'],
    prepMinutes: 10,
    cookMinutes: 20,
    nutrition: { kcal: 512.4, proteinG: 24, carbsG: 80, fatG: 6, fibreG: null },
    missingNutrients: ['FIBRE'],
    nutritionSources: ['SAMPLE'],
    allergens: [],
    diets: ['VEGETARIAN', 'VEGAN'],
    ingredientIds: ['i1', 'i2'],
    ingredients: ['Lentils', 'Rice'],
    sourceAuthor: 'Alice',
    nutritionist,
    problems: [],
    ...changes,
  }
}

export const oats = meal({
  mealId: 'oats',
  name: 'Oats with yoghurt',
  category: 'BREAKFAST',
  priceCents: 550,
  allergens: ['MILK', 'CEREALS_CONTAINING_GLUTEN'],
  diets: ['VEGETARIAN'],
  ingredients: ['Oats', 'Yoghurt'],
})

export const stew = meal({ mealId: 'stew', name: 'Lentil stew', priceCents: 850 })

export function plan(changes: Partial<Schemas['MenuPlanView']> = {}): Schemas['MenuPlanView'] {
  const total = { kcal: 1024, proteinG: 48, carbsG: 160, fatG: 12, fibreG: null }
  return {
    planId: 'p1',
    planVersionId: 'pv1',
    market: 'DE',
    name: 'Vegetarian week',
    goal: 'Varied food',
    description: 'Breakfast and lunch on two days.',
    diet: 'VEGETARIAN',
    categories: ['BREAKFAST', 'LUNCH'],
    firstWeek: '2027-01-04',
    retiredFrom: null,
    nutritionist,
    weeklyPriceCents: 2880,
    slots: (['MONDAY', 'TUESDAY'] as const).flatMap((weekday) => [
      { week: 1, weekday, category: 'BREAKFAST' as const, option: 0, mealId: 'oats' },
      { week: 1, weekday, category: 'LUNCH' as const, option: 0, mealId: 'dal' },
      { week: 1, weekday, category: 'LUNCH' as const, option: 1, mealId: 'stew' },
    ]),
    meals: [oats, meal(), stew],
    dailyNutrition: [
      { week: 1, weekday: 'MONDAY', total, missing: ['FIBRE'] },
      { week: 1, weekday: 'TUESDAY', total, missing: ['FIBRE'] },
    ],
    ...changes,
  }
}

export const address: Schemas['AddressView'] = {
  market: 'DE',
  recipientName: 'Alice Example',
  street: 'Herdweg',
  houseNumber: '1',
  postcode: '70173',
  city: 'Stuttgart',
  region: null,
  lines: ['Herdweg 1', '70173 Stuttgart'],
  phone: '+49 711 1234567',
  instructions: '',
  unattendedAllowed: false,
  verified: true,
  covered: true,
  validFromWeek: '2026-12-21',
}

/** What a customer has told us so far; everything unless told otherwise. */
export function customerHas({
  wishes = true,
  noAllergy = true,
  addresses = [address],
}: { wishes?: boolean; noAllergy?: boolean; addresses?: Schemas['AddressView'][] } = {}) {
  answers('/me/dietary-profile', {
    diet: null,
    excludedIngredients: [],
    cuisines: [],
    goals: [],
    noAllergyConfirmed: noAllergy,
    saved: wishes,
  })
  answers('/me/addresses', addresses)
  answers('/me/invoices', [])
  answers('/cuisines', ['Sample'])
}

export function subscription(changes: Partial<Schemas['SubscriptionView']> = {}): Schemas['SubscriptionView'] {
  return {
    id: 's1',
    contractNo: 'ABCD-EFGH-JKLM',
    market: 'DE',
    planId: 'p1',
    planName: 'Vegetarian week',
    status: 'ACTIVE',
    categories: ['BREAKFAST', 'LUNCH'],
    days: ['MONDAY', 'TUESDAY'],
    windows: ['EVENING_BEFORE'],
    portions: 1,
    startWeek: '2027-01-04',
    endWeek: null,
    pauseFrom: null,
    pauseUntil: null,
    nextChargedWeek: '2027-01-11',
    nextChargeAt: '2027-01-07T11:00:00Z',
    ...changes,
  }
}

type Cell = Schemas['CheckoutCell']
export const cells: Cell[] = [
  { date: '2027-01-04', category: 'BREAKFAST', window: 'EVENING_BEFORE', meal: oats, leftOut: false, swaps: [] },
  { date: '2027-01-04', category: 'LUNCH', window: 'EVENING_BEFORE', meal: meal(), leftOut: false, swaps: [stew] },
]

export function preview(changes: Partial<Schemas['CheckoutPreview']> = {}): Schemas['CheckoutPreview'] {
  return {
    planName: 'Vegetarian week',
    startWeek: '2027-01-04',
    cells,
    mealsCents: 1440,
    deliveries: 1,
    deliveryFeeCents: 250,
    totalCents: 1690,
    taxes: [{ taxPercent: 7, grossCents: 1690, taxCents: 111, shares: [{ name: 'VAT', percent: 7, cents: 111 }] }],
    renewsWeekly: true,
    cancelBy: '2027-01-07T11:00:00Z',
    blockers: [],
    payable: true,
    ...changes,
  }
}

type WeekMeal = Schemas['WeekMealView']
export function weekMeal(changes: Partial<WeekMeal> = {}): WeekMeal {
  return {
    id: 'm1',
    date: '2027-01-04',
    category: 'LUNCH',
    portionNo: 1,
    status: 'SCHEDULED',
    name: 'Lentils with rice',
    priceCents: 890,
    window: 'EVENING_BEFORE',
    expectedFrom: '2027-01-03T16:00:00Z',
    expectedUntil: '2027-01-03T19:00:00Z',
    changed: false,
    details: meal(),
    ...changes,
  }
}

export function week(changes: Partial<Schemas['WeekView']> = {}): Schemas['WeekView'] {
  return {
    week: '2027-01-04',
    market: 'DE',
    status: 'OPEN',
    paid: false,
    changeable: true,
    lockAt: '2026-12-31T11:00:00Z',
    chargeAt: null,
    deliveryFeeCents: 250,
    totalCents: 1690,
    meals: [weekMeal({ id: 'm0', category: 'BREAKFAST', name: 'Oats with yoghurt', priceCents: 550, details: oats }), weekMeal()],
    ...changes,
  }
}
