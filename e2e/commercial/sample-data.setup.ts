import { type APIRequestContext, type Browser, expect, test as setup } from '@playwright/test'
import { alice, bob, operator } from '../tests/users'
import { type Country, GERMANY, INDIA } from './sample-countries'
import { type Caller, type Id, confirmationMails, newConfirmationToken, signedIn } from './helpers'

// DEVELOPMENT ONLY. Fills an empty development stack with an open area in each country, its partners and plans, the way real
// people would: every step goes through the API and its checks. Numbers and names are invented. Does nothing when the
// plans of a country are already there. Alice is the nutritionist, Bob runs the kitchens, each has a delivery company, and the
// operator checks them.

const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']
const CATEGORIES = ['BREAKFAST', 'LUNCH', 'DINNER']
const WINDOWS = ['EVENING_BEFORE', 'MORNING', 'MIDDAY']
const PASSED = { rights: true, allergens: true, nutrition: true, foodSafety: true, claims: true }

/** Confirms the address with the link from the mail, like everybody else. */
async function confirmEmail(caller: Caller) {
  if ((await caller.get<{ emailVerified: boolean }>('/me')).emailVerified) {
    return
  }
  const known = await confirmationMails(caller.email)
  await caller.send('POST', '/me/email-verification')
  const token = await newConfirmationToken(caller.email, known)
  await caller.send('POST', '/registration/verify', { token })
}

type Verification = { id: string; kitchenId: string | null; documents: Id[] }

/** An application with every document, checked and approved by the operator. */
async function approve(
  { market, details }: Country,
  owner: Caller,
  staff: Caller,
  organisationId: string,
  kitchenId: string | null,
  papers: string[],
) {
  const mine = () => owner.get<Verification[]>(`/organisations/${organisationId}/verifications`)
  const verification = (await mine()).find((item) => (item.kitchenId ?? null) === kitchenId)
  expect(verification, 'the application exists').toBeTruthy()
  const path = `/verifications/${verification?.id}`

  await owner.send('PUT', `${path}/details`, {
    ...details,
    publicTitle: 'Dietitian (sample)',
    qualification: 'State-certified dietitian',
    issuer: 'Sample authority',
    vehicle: 'BICYCLE',
    insulatedTransport: true,
  })
  for (const paper of papers) {
    await owner.upload(`${path}/documents?type=${paper}&issuedOn=2026-01-01`)
  }
  const { partnerTerms } = await owner.get<{ partnerTerms: { version: string } }>(`/markets/${market}/legal`)
  await owner.send('POST', `${path}/submit`, { termsVersion: partnerTerms.version })

  const submitted = (await mine()).find((item) => item.id === verification?.id)
  const validUntil = dateIn(700)
  for (const document of submitted?.documents ?? []) {
    await staff.send('POST', `/operator${path}/documents/${document.id}/check`, { result: 'PASSED', validUntil })
  }
  await staff.send('POST', `/operator${path}/decision`, { decision: 'APPROVED', reason: 'Sample data' })
}

const dateIn = (days: number) => new Date(Date.now() + days * 86_400_000).toISOString().slice(0, 10)

/** The Monday after next: next week may be locked already. */
const firstWeek = () => dateIn(14 - ((new Date().getUTCDay() + 6) % 7))

async function ingredients({ ingredients: wantedOnes }: Country, staff: Caller): Promise<Map<string, string>> {
  const key = (name: string) => name.toLowerCase().replaceAll(' ', '-')
  const list = () => staff.get<{ id: string; key: string; name: string; status: string }[]>('/operator/ingredients')
  const known = new Set((await list()).map((item) => item.key))
  const missing = wantedOnes.filter((item) => !known.has(key(item.name)))
  if (missing.length > 0) {
    await staff.send('POST', '/operator/catalogue/import', {
      formatVersion: 1,
      sources: [{ name: 'SAMPLE', version: '1', licence: 'Invented values for development.' }],
      ingredients: missing.map(({ name, dietClass, allergens, values: [proteinG, carbsG, fatG, fibreG] }) => ({
        key: key(name),
        name,
        purchaseChannel: 'SUPERMARKET',
        groceryCategory: 'sample',
        dietClass,
        allergens,
        composition: {
          sourceName: 'SAMPLE',
          sourceVersion: '1',
          sourceRecordRef: key(name),
          kcal: null,
          proteinG,
          carbsG,
          fatG,
          fibreG,
        },
      })),
      recipes: [],
    })
  }
  const wanted = new Set(wantedOnes.map((item) => key(item.name)))
  const mine = async (status: string) =>
    (await list()).filter((item) => wanted.has(item.key) && item.status === status).map((item) => item.id)
  for (const [from, to] of [
    ['DRAFT', 'REVIEWED'],
    ['REVIEWED', 'PUBLISHED'],
  ] as const) {
    const ids = await mine(from)
    if (ids.length > 0) {
      await staff.send('POST', '/operator/ingredients/status', { ids, status: to })
    }
  }
  return new Map((await list()).filter((item) => wanted.has(item.key)).map((item) => [item.name, item.id]))
}

const PERMISSIONS = ['CONFIGURATION', 'OPERATIONS', 'FINANCE', 'CONTENT_REVIEW', 'SUPPORT', 'RECALL', 'AUDIT']

/** Submitted by the author, reviewed by the operator, published by the author. */
async function publish(author: Caller, staff: Caller, kind: 'RECIPE' | 'PLAN', id: string, week?: string) {
  await author.send('POST', `/content/${kind}/${id}/submission`)
  await staff.send('POST', `/operator/content/${kind}/${id}/review`, { checklist: PASSED, approve: true })
  await author.send('POST', `/content/${kind}/${id}/publication`, week ? { firstWeek: week } : {})
}

for (const country of [GERMANY, INDIA]) {
  setup(`sample plans and meals: ${country.market}`, async ({ browser, request }) => {
    setup.setTimeout(180_000)
    await fill(country, browser, request)
  })
}

async function fill(country: Country, browser: Browser, request: APIRequestContext) {
  const { market, postcodes } = country
  const staff = await signedIn(browser, operator)
  await confirmEmail(staff)
  // Also when the sample data is older than a permission.
  const given = await staff.get<string[]>('/me/permissions')
  for (const permission of PERMISSIONS.filter((item) => !given.includes(item))) {
    await staff.send('POST', '/operator/permissions', { email: staff.email, permission })
  }

  const [postcode] = postcodes
  const plans = (await (await request.get(`/api/v1/menu/plans?market=${market}&postcode=${postcode}`)).json()) as { name: string }[]
  if (plans.some((plan) => plan.name === country.plans.at(-1)?.name)) {
    return
  }

  const nutritionist = await signedIn(browser, alice)
  const cook = await signedIn(browser, bob)
  for (const person of [nutritionist, cook]) {
    await confirmEmail(person)
  }

  const areas = await staff.get<{ id: string; status: string; market: string; postcodes: string[] }[]>('/operator/areas')
  const area =
    areas.find((item) => item.market === market && item.postcodes.includes(postcode)) ??
    (await staff.send<{ id: string; status: string }>('POST', '/operator/areas', {
      name: country.area,
      market,
      postcodes,
    }))

  const practice = await nutritionist.send('POST', '/organisations', { market, type: 'NUTRITIONIST', name: country.practice })
  await approve(country, nutritionist, staff, practice.id, null, ['QUALIFICATION'])

  const kitchens = await cook.send('POST', '/organisations', { market, type: 'KITCHEN', name: country.kitchenCompany })
  const rate = (kind: string, amountCents: number) => ({ kind, amountCents, validFrom: dateIn(0) })
  await staff.send('POST', `/operator/organisations/${kitchens.id}/rates`, rate('PORTION_COOKED', country.cookedCents))
  const kitchenIds: string[] = []
  for (const name of country.kitchens) {
    const kitchen = await cook.send('POST', `/organisations/${kitchens.id}/kitchens`, {
      name,
      ...country.kitchenAddress,
      postcode,
      allergens: country.allergens,
    })
    await approve(country, cook, staff, kitchens.id, kitchen.id, [
      'FOOD_BUSINESS_REGISTRATION',
      'HYGIENE_PLAN',
      'INSURANCE',
      'STAFF_INSTRUCTION',
    ])
    await cook.send('PUT', `/kitchens/${kitchen.id}/setup`, {
      dailyPortions: 200,
      hours: DAYS.map((weekday) => ({ weekday, opens: '07:00', closes: '18:00' })),
      categories: CATEGORIES.map((category) => ({ category })),
      cuisines: [],
      diets: ['VEGAN', 'VEGETARIAN'],
      days: [],
    })
    kitchenIds.push(kitchen.id)
  }

  for (const [owner, name] of [
    [nutritionist, country.couriers[0]],
    [cook, country.couriers[1]],
  ] as const) {
    const courier = await owner.send('POST', '/organisations', { market, type: 'DELIVERY', name })
    await approve(country, owner, staff, courier.id, null, ['IDENTITY', 'INSURANCE', 'COOLING_EQUIPMENT'])
    await owner.send('PUT', `/organisations/${courier.id}/availability`, {
      slots: WINDOWS.flatMap((window) => DAYS.map((weekday) => ({ areaId: area.id, window, weekday }))),
    })
  }
  if (area.status !== 'OPEN') {
    await staff.send('POST', `/operator/areas/${area.id}/open`)
  }

  const ingredientIds = await ingredients(country, staff)
  const mealIds = new Map<string, string>()
  for (const { name, category, priceCents, parts } of country.meals) {
    const recipe = await nutritionist.send<{ id: string; recipeId: string }>(
      'POST',
      `/organisations/${practice.id}/recipes`,
      {
        name,
        description: 'A sample meal for development.',
        category,
        cuisine: country.cuisine,
        prepMinutes: 10,
        cookMinutes: 20,
        servings: 1,
        servingSizeG: 300,
        forSale: true,
        lines: Object.entries(parts).map(([ingredient, quantity]) => ({
          ingredientId: ingredientIds.get(ingredient),
          quantity,
          unit: 'GRAM',
          lossPercent: 0,
        })),
        steps: ['Cook everything until it is done.'],
        extraAllergens: [],
        storage: 'Refrigerated',
        maxStorageCelsius: 5,
        minCoreCelsius: 75,
        shelfLifeDays: 3,
        reheating: 'Five minutes at 180 degrees',
        shared: false,
        source: {
          type: 'ORIGINAL_WORK',
          author: 'Sample author',
          licenceUnlimited: false,
          commercialRights: true,
          declared: true,
        },
      },
    )
    await publish(nutritionist, staff, 'RECIPE', recipe.id)
    const { mealId } = await staff.send<{ mealId: string }>('POST', '/operator/meals', {
      recipeId: recipe.recipeId,
      market,
      meal: { category, portionG: 300, packaging: 'Reusable bowl', useByDays: 2, priceCents, taxPercent: country.taxPercent, kitchenIds },
    })
    await staff.send('POST', `/operator/meals/${mealId}/activation`, { active: true })
    mealIds.set(name, mealId)
  }

  for (const { name, goal, meals } of country.plans) {
    const slots = CATEGORIES.flatMap((category) => {
      const taking = country.meals.filter((meal) => meal.category === category && meals.includes(meal.name))
      return DAYS.flatMap((weekday, day) =>
        taking.map((meal, index) => ({
          week: 1,
          weekday,
          category,
          option: (index + day) % taking.length,
          mealId: mealIds.get(meal.name),
        })),
      )
    })
    const plan = await nutritionist.send('POST', `/organisations/${practice.id}/plans`, {
      name,
      goal,
      description: 'A sample week with breakfast, lunch and dinner on every day.',
      weeks: 1,
      categories: CATEGORIES,
      slots,
    })
    await publish(nutritionist, staff, 'PLAN', plan.id, firstWeek())
  }
}
