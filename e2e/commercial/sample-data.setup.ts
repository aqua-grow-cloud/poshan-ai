import { type APIResponse, type Browser, expect, type Page, test as setup } from '@playwright/test'
import { keycloakLogin } from '../tests/helpers'
import { alice, bob, operator } from '../tests/users'

// DEVELOPMENT ONLY. Fills an empty development stack with an open area, its partners and one plan, the way real
// people would: every step goes through the API and its checks. Numbers and names are invented. Does nothing when the
// plan is already there. Alice is the nutritionist, Bob runs the kitchens, each has a delivery company, and the
// operator checks them.

const PLAN = 'Sample week: vegetarian'
const POSTCODES = ['70173', '70174', '70176']
const MAILPIT = process.env.MAILPIT_URL ?? 'http://localhost:8025'
const DAYS = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']
const WINDOWS = ['EVENING_BEFORE', 'MORNING', 'MIDDAY']
const PASSED = { rights: true, allergens: true, nutrition: true, foodSafety: true, claims: true }

type Id = { id: string }

/** Calls the API as the person who is signed in on a page. */
class Caller {
  constructor(
    readonly page: Page,
    readonly email: string,
  ) {}

  async get<T>(path: string): Promise<T> {
    return this.read<T>('GET', path, await this.page.request.get(`/api/v1${path}`))
  }

  async send<T = Id>(method: 'POST' | 'PUT', path: string, data?: object): Promise<T> {
    const options = { method, headers: await this.csrf(), ...(data ? { data } : {}) }
    return this.read<T>(method, path, await this.page.request.fetch(`/api/v1${path}`, options))
  }

  async upload(path: string): Promise<void> {
    const file = { name: 'sample.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.7 sample') }
    const response = await this.page.request.post(`/api/v1${path}`, {
      headers: await this.csrf(),
      multipart: { file },
    })
    await this.read('POST', path, response)
  }

  private async csrf() {
    const cookies = await this.page.context().cookies()
    const token = cookies.find((cookie) => cookie.name === 'XSRF-TOKEN')?.value ?? ''
    return { 'X-XSRF-TOKEN': decodeURIComponent(token) }
  }

  private async read<T>(method: string, path: string, response: APIResponse): Promise<T> {
    const body = await response.text()
    expect(response.ok(), `${method} ${path} answered ${response.status()}: ${body}`).toBe(true)
    return (body ? JSON.parse(body) : null) as T
  }
}

async function signedIn(browser: Browser, user: { email: string; password: string }): Promise<Caller> {
  const page = await (await browser.newContext()).newPage()
  await page.goto('/')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page).toHaveURL(keycloakLogin)
  await page.locator('#username').fill(user.email)
  await page.locator('#password').fill(user.password)
  await page.getByRole('button', { name: 'Sign In' }).click()
  await expect(page.getByRole('button', { name: 'Sign out' })).toBeVisible()
  return new Caller(page, user.email)
}

/** Confirms the address with the link from the mail, like everybody else. */
async function confirmEmail(caller: Caller) {
  if ((await caller.get<{ emailVerified: boolean }>('/me')).emailVerified) {
    return
  }
  const query = encodeURIComponent(`to:${caller.email} subject:"Confirm your email address"`)
  const mails = async () =>
    (await (await fetch(`${MAILPIT}/api/v1/search?query=${query}`)).json()) as { messages: { ID: string }[] }
  const known = new Set((await mails()).messages.map((mail) => mail.ID))
  await caller.send('POST', '/me/email-verification')

  let id: string | undefined
  await expect(async () => {
    id = (await mails()).messages.find((mail) => !known.has(mail.ID))?.ID
    expect(id, 'the mail has arrived').toBeTruthy()
  }).toPass({ timeout: 15_000 })
  const mail = (await (await fetch(`${MAILPIT}/api/v1/message/${id}`)).json()) as { Text: string }
  const token = /\/verify-email#(\S+)/.exec(mail.Text)?.[1]
  await caller.send('POST', '/registration/verify', { token })
}

type Verification = { id: string; kitchenId: string | null; documents: Id[] }

/** An application with every document, checked and approved by the operator. */
async function approve(owner: Caller, staff: Caller, organisationId: string, kitchenId: string | null, papers: string[]) {
  const mine = () => owner.get<Verification[]>(`/organisations/${organisationId}/verifications`)
  const verification = (await mine()).find((item) => (item.kitchenId ?? null) === kitchenId)
  expect(verification, 'the application exists').toBeTruthy()
  const path = `/verifications/${verification?.id}`

  await owner.send('PUT', `${path}/details`, {
    legalName: 'Sample GmbH',
    taxNumber: '99/123/45678',
    iban: 'DE89370400440532013000', // the well-known example number
    publicTitle: 'Dietitian (sample)',
    qualification: 'State-certified dietitian',
    issuer: 'Sample authority',
    vehicle: 'BICYCLE',
    insulatedTransport: true,
  })
  for (const paper of papers) {
    await owner.upload(`${path}/documents?type=${paper}&issuedOn=2026-01-01`)
  }
  const { partnerTermsVersion } = await owner.get<{ partnerTermsVersion: string }>('/registration/terms')
  await owner.send('POST', `${path}/submit`, { termsVersion: partnerTermsVersion })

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

// Per 100 g: protein, carbohydrate, fat, fibre.
const INGREDIENTS = [
  { name: 'Sample oats', dietClass: 'VEGAN', values: [13, 59, 7, 10], allergens: ['CEREALS_CONTAINING_GLUTEN'] },
  { name: 'Sample lentils', dietClass: 'VEGAN', values: [24, 50, 2, 17], allergens: [] },
  { name: 'Sample rice', dietClass: 'VEGAN', values: [7, 78, 1, 1], allergens: [] },
  { name: 'Sample yoghurt', dietClass: 'VEGETARIAN', values: [4, 5, 4, 0], allergens: ['MILK'] },
  { name: 'Sample vegetables', dietClass: 'VEGAN', values: [2, 6, 0, 3], allergens: [] },
]

const MEALS = [
  { name: 'Oats with yoghurt', category: 'BREAKFAST', priceCents: 550, parts: { 'Sample oats': 60, 'Sample yoghurt': 240 } },
  { name: 'Oats with vegetables', category: 'BREAKFAST', priceCents: 520, parts: { 'Sample oats': 80, 'Sample vegetables': 220 } },
  { name: 'Lentils with rice', category: 'LUNCH', priceCents: 890, parts: { 'Sample lentils': 90, 'Sample rice': 80, 'Sample vegetables': 130 } },
  { name: 'Rice with vegetables', category: 'LUNCH', priceCents: 850, parts: { 'Sample rice': 100, 'Sample vegetables': 200 } },
  { name: 'Lentil stew', category: 'DINNER', priceCents: 950, parts: { 'Sample lentils': 100, 'Sample vegetables': 200 } },
  { name: 'Rice with yoghurt', category: 'DINNER', priceCents: 920, parts: { 'Sample rice': 90, 'Sample yoghurt': 210 } },
]

async function ingredients(staff: Caller): Promise<Map<string, string>> {
  const key = (name: string) => name.toLowerCase().replaceAll(' ', '-')
  const list = () => staff.get<{ id: string; key: string; name: string; status: string }[]>('/operator/ingredients')
  const known = new Set((await list()).map((item) => item.key))
  const missing = INGREDIENTS.filter((item) => !known.has(key(item.name)))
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
  const wanted = new Set(INGREDIENTS.map((item) => key(item.name)))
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

/** Submitted by the author, reviewed by the operator, published by the author. */
async function publish(author: Caller, staff: Caller, kind: 'RECIPE' | 'PLAN', id: string, week?: string) {
  await author.send('POST', `/content/${kind}/${id}/submission`)
  await staff.send('POST', `/operator/content/${kind}/${id}/review`, { checklist: PASSED, approve: true })
  await author.send('POST', `/content/${kind}/${id}/publication`, week ? { firstWeek: week } : {})
}

setup('sample plans and meals', async ({ browser, request }) => {
  setup.setTimeout(180_000)
  const postcode = POSTCODES[0]
  const plans = (await (await request.get(`/api/v1/menu/plans?postcode=${postcode}`)).json()) as { name: string }[]
  if (plans.some((plan) => plan.name === PLAN)) {
    return
  }

  const nutritionist = await signedIn(browser, alice)
  const cook = await signedIn(browser, bob)
  const staff = await signedIn(browser, operator)
  for (const person of [nutritionist, cook, staff]) {
    await confirmEmail(person)
  }
  for (const permission of ['CONFIGURATION', 'OPERATIONS', 'FINANCE', 'CONTENT_REVIEW']) {
    await staff.send('POST', '/operator/permissions', { email: staff.email, permission })
  }

  const areas = await staff.get<{ id: string; status: string; postcodes: string[] }[]>('/operator/areas')
  const area =
    areas.find((item) => item.postcodes.includes(postcode ?? '')) ??
    (await staff.send<{ id: string; status: string }>('POST', '/operator/areas', {
      name: 'Stuttgart centre (sample)',
      timeZone: 'Europe/Berlin',
      postcodes: POSTCODES,
    }))

  const practice = await nutritionist.send('POST', '/organisations', { type: 'NUTRITIONIST', name: 'Sample Nutrition' })
  await approve(nutritionist, staff, practice.id, null, ['QUALIFICATION'])

  const kitchens = await cook.send('POST', '/organisations', { type: 'KITCHEN', name: 'Sample Kitchens' })
  const rate = (kind: string, amountCents: number) => ({ kind, amountCents, validFrom: dateIn(0) })
  await staff.send('POST', `/operator/organisations/${kitchens.id}/rates`, rate('PORTION_COOKED', 400))
  const kitchenIds: string[] = []
  for (const name of ['Sample Kitchen North', 'Sample Kitchen South']) {
    const kitchen = await cook.send('POST', `/organisations/${kitchens.id}/kitchens`, {
      name,
      street: 'Herdweg',
      houseNumber: '1',
      postcode,
      city: 'Stuttgart',
      phone: '+49 711 1234567',
      allergens: ['MILK', 'CEREALS_CONTAINING_GLUTEN'],
    })
    await approve(cook, staff, kitchens.id, kitchen.id, [
      'FOOD_BUSINESS_REGISTRATION',
      'HYGIENE_PLAN',
      'INSURANCE',
      'STAFF_INSTRUCTION',
    ])
    await cook.send('PUT', `/kitchens/${kitchen.id}/setup`, {
      dailyPortions: 200,
      hours: DAYS.map((weekday) => ({ weekday, opens: '07:00', closes: '18:00' })),
      categories: ['BREAKFAST', 'LUNCH', 'DINNER'].map((category) => ({ category })),
      cuisines: [],
      diets: ['VEGAN', 'VEGETARIAN'],
      days: [],
    })
    kitchenIds.push(kitchen.id)
  }

  for (const [owner, name] of [
    [nutritionist, 'Sample Couriers East'],
    [cook, 'Sample Couriers West'],
  ] as const) {
    const courier = await owner.send('POST', '/organisations', { type: 'DELIVERY', name })
    await approve(owner, staff, courier.id, null, ['IDENTITY', 'INSURANCE', 'COOLING_EQUIPMENT'])
    await owner.send('PUT', `/organisations/${courier.id}/availability`, {
      slots: WINDOWS.flatMap((window) => DAYS.map((weekday) => ({ areaId: area.id, window, weekday }))),
    })
  }
  if (area.status !== 'OPEN') {
    await staff.send('POST', `/operator/areas/${area.id}/open`)
  }

  const ingredientIds = await ingredients(staff)
  const mealIds: string[] = []
  for (const { name, category, priceCents, parts } of MEALS) {
    const recipe = await nutritionist.send<{ id: string; recipeId: string }>(
      'POST',
      `/organisations/${practice.id}/recipes`,
      {
        name,
        description: 'A sample meal for development.',
        category,
        cuisine: 'Sample',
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
      meal: { category, portionG: 300, packaging: 'Reusable bowl', useByDays: 2, priceCents, taxPercent: 7, kitchenIds },
    })
    await staff.send('POST', `/operator/meals/${mealId}/activation`, { active: true })
    mealIds.push(mealId)
  }

  // Each category has two meals; they take turns, and the other one is always offered as a swap.
  const slots = DAYS.flatMap((weekday, day) =>
    MEALS.map(({ category }, index) => ({
      week: 1,
      weekday,
      category,
      option: (index + day) % 2,
      mealId: mealIds[index],
    })),
  )
  const plan = await nutritionist.send('POST', `/organisations/${practice.id}/plans`, {
    name: PLAN,
    goal: 'Varied vegetarian food',
    description: 'A sample week with breakfast, lunch and dinner on every day.',
    weeks: 1,
    categories: ['BREAKFAST', 'LUNCH', 'DINNER'],
    slots,
  })
  await publish(nutritionist, staff, 'PLAN', plan.id, firstWeek())
})
