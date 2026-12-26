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
  recipientName: 'Alice Example',
  street: 'Herdweg',
  houseNumber: '1',
  postcode: '70173',
  city: 'Stuttgart',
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
  answers('/cuisines', ['Sample'])
}
