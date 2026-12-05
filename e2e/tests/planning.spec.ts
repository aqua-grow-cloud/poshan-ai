import { expect, type Page, test } from '@playwright/test'
import {
  createFamilyWithAdminLink,
  joinThroughLink,
  newRun,
  personOf,
  postFromPage,
  signIn,
  signInAfterJoin,
} from './helpers'
import { alice, operator } from './users'

// Fresh names for every run, so the test can run again against the same development stack. The development profile
// plans with a deterministic fake instead of Claude, so this journey needs no key and costs nothing.
const run = newRun()
const named = (base: string) => `${base} ${run}`
const key = (base: string) => `${base.toLowerCase().replaceAll(' ', '-')}-${run}`

const macros = (protein: number, carbs: number, fat: number, fibre: number) => ({
  sourceName: 'TEST-ONLY',
  sourceVersion: '0',
  sourceRecordRef: `T-${run}`,
  proteinG: protein,
  carbsG: carbs,
  fatG: fat,
  fibreG: fibre,
})

const ingredient = (base: string, diet: string, composition: object) => ({
  key: key(base),
  name: named(base),
  purchaseChannel: 'SUPERMARKET',
  groceryCategory: 'test',
  dietClass: diet,
  allergens: [],
  composition,
})

const recipe = (base: string, ingredients: string[]) => ({
  key: key(base),
  name: named(base),
  description: 'A test recipe with invented numbers.',
  // A cuisine of its own, so the person's preferences select exactly these recipes however many others the shared
  // development catalogue already holds from earlier runs.
  cuisine: named('Cuisine'),
  prepMinutes: 5,
  cookMinutes: 20,
  difficulty: 'EASY',
  servings: 2,
  ingredients: ingredients.map((item) => ({ ingredientKey: key(item), quantityG: 100, estimated: false })),
  steps: ['Cook it.'],
})

// Six recipes with complete invented macros. "Jeera rice" is the only one that uses ghee, which the person avoids.
const catalogueFile = () =>
  Buffer.from(
    JSON.stringify({
      formatVersion: 1,
      sources: [{ name: 'TEST-ONLY', version: '0', licence: 'Invented values for automated tests.' }],
      ingredients: [
        ingredient('Rice', 'VEGAN', macros(7, 78, 0.6, 1.2)),
        ingredient('Ghee', 'VEGETARIAN', macros(0, 0, 100, 0)),
        ingredient('Potato', 'VEGAN', macros(2, 17, 0.1, 2.2)),
        ingredient('Chickpeas', 'VEGAN', macros(9, 27, 2.6, 7.6)),
        ingredient('Lentils', 'VEGAN', macros(9, 20, 0.4, 7.9)),
      ],
      recipes: [
        recipe('Jeera rice', ['Rice', 'Ghee']),
        recipe('Plain rice', ['Rice']),
        recipe('Aloo chana', ['Potato', 'Chickpeas']),
        recipe('Dal', ['Lentils']),
        recipe('Rice and dal', ['Rice', 'Lentils']),
        recipe('Chana rice', ['Chickpeas', 'Rice']),
      ],
    }),
  )

/** The names of every recipe planned in the person's current week, as the API reports them. */
async function plannedNames(page: Page): Promise<string[]> {
  const plan = (await (await page.request.get('/api/v1/me/meal-plan')).json()) as {
    days: { entries: { recipe?: { name: string } | null }[] }[]
  }
  return plan.days.flatMap((day) => day.entries.map((entry) => entry.recipe?.name ?? ''))
}

/** Today's label on the plan page, worked out by the browser itself so it matches however it formats dates. */
async function todayLabel(page: Page): Promise<{ label: string; daysLeftInWeek: number }> {
  return page.evaluate(() => {
    const berlin = { timeZone: 'Europe/Berlin' } as const
    const label = new Date().toLocaleDateString('en-GB', { weekday: 'short', day: 'numeric', month: 'short', ...berlin })
    const weekday = new Date().toLocaleDateString('en-US', { weekday: 'short', ...berlin })
    const isoWeekday = ['Mon', 'Tue', 'Wed', 'Thu', 'Fri', 'Sat', 'Sun'].indexOf(weekday) + 1
    return { label, daysLeftInWeek: 8 - isoWeekday }
  })
}

test('a person sets preferences, plans by hand and with the AI, and nobody else sees the plan', async ({ browser }) => {
  const priya = personOf(run, 'Priya')
  const arjun = personOf(run, 'Arjun')
  const familyName = named('Planning family')

  const operatorPage = await (await browser.newContext()).newPage()
  const priyaPage = await (await browser.newContext()).newPage()
  const arjunPage = await (await browser.newContext()).newPage()
  const alicePage = await (await browser.newContext()).newPage()

  // 1. The operator imports the catalogue and publishes everything, then makes a family for Priya.
  await signIn(operatorPage, operator)
  await operatorPage.goto('/operator/catalogue')
  await operatorPage
    .getByLabel('Catalogue file (.json)')
    .setInputFiles({ name: 'catalogue.json', mimeType: 'application/json', buffer: catalogueFile() })
  await expect(operatorPage.getByRole('status').filter({ hasText: 'Imported:' })).toContainText('5 ingredients created')
  for (const kind of ['ingredients', 'recipes'] as const) {
    const items = (await (await operatorPage.request.get(`/api/v1/operator/${kind}`)).json()) as { id: string; name: string }[]
    for (const item of items.filter((candidate) => candidate.name.endsWith(` ${run}`))) {
      await postFromPage(operatorPage, `/api/v1/operator/${kind}/${item.id}/status`, { status: 'REVIEWED' })
      await postFromPage(operatorPage, `/api/v1/operator/${kind}/${item.id}/status`, { status: 'PUBLISHED' })
    }
  }
  const adminLink = await createFamilyWithAdminLink(operatorPage, familyName)

  // 2. Priya joins, signs in, and makes a link for Arjun, who joins the same family.
  await joinThroughLink(priyaPage, adminLink, priya, familyName)
  await signInAfterJoin(priyaPage, priya)
  await expect(priyaPage.getByRole('heading', { name: `Hello, ${priya.firstName} ${priya.lastName}` })).toBeVisible()
  const memberLink = (await (await postFromPage(priyaPage, '/api/v1/family/invitations', { label: 'Arjun' })).json()) as {
    joinUrl: string
  }
  await joinThroughLink(arjunPage, memberLink.joinUrl, arjun, familyName)
  await signInAfterJoin(arjunPage, arjun)
  await expect(arjunPage.getByRole('heading', { name: `Hello, ${arjun.firstName} ${arjun.lastName}` })).toBeVisible()

  // 3. Priya likes only this run's cuisine and avoids ghee.
  await priyaPage.goto('/profile')
  await priyaPage.getByRole('checkbox', { name: named('Cuisine') }).check()
  await priyaPage.getByLabel('Search ingredients to avoid').fill(`Ghee ${run}`)
  await priyaPage.getByRole('button', { name: `Avoid ${named('Ghee')}` }).click()
  await priyaPage.getByRole('button', { name: 'Save preferences' }).click()
  await expect(priyaPage.getByRole('status')).toHaveText('Saved.')

  // 4. The recipe with ghee is not offered, but she can adapt it: the AI (the fake, in development) proposes a swap,
  // she sees the change and the nutrition before and after, saves it, and plans her own version for breakfast.
  const { label, daysLeftInWeek } = await todayLabel(priyaPage)
  await priyaPage.goto('/plan')
  await priyaPage.getByRole('button', { name: `Add breakfast on ${label}` }).click()
  const adaptSection = priyaPage.getByRole('region', { name: 'Recipes I could adapt' })
  await expect(adaptSection.getByText(named('Jeera rice'))).toBeVisible()
  await expect(adaptSection.getByText(new RegExp(`contains Ghee ${run}`))).toBeVisible()
  await adaptSection.getByRole('button', { name: `Adapt ${named('Jeera rice')} for me` }).click()
  const proposal = adaptSection.getByRole('group', { name: `Proposed changes to ${named('Jeera rice')}` })
  await expect(proposal.getByText(new RegExp(`instead of Ghee ${run}`))).toBeVisible()
  await expect(proposal.getByRole('row', { name: /Energy/ })).toContainText('kcal')
  await proposal.getByRole('button', { name: 'Save this version' }).click()
  await expect(adaptSection.getByRole('status')).toContainText(`Saved “${named('Jeera rice')} (adapted)”`)
  const picker = priyaPage.getByRole('region', { name: 'Pick a recipe' })
  await picker.getByLabel('Filter by name').fill(run)
  await picker.getByRole('button', { name: new RegExp(`${named('Jeera rice')} \\(adapted\\).*adapted for you from`) }).click()
  await expect(priyaPage.getByRole('region', { name: label }).getByText('(adapted for you)')).toBeVisible()

  // 5. By hand: a dinner today shows what one serving of each planned recipe comes to; the original is still not offered.
  await priyaPage.getByRole('button', { name: `Add dinner on ${label}` }).click()
  await picker.getByLabel('Filter by name').fill(run)
  await expect(picker.getByRole('button', { name: new RegExp(named('Plain rice')) })).toBeVisible()
  // The catalogue recipe with ghee is not offered; only the person's own adapted version is, and it is already planned.
  await expect(picker.getByRole('button', { name: new RegExp(`^${named('Jeera rice')} · `) })).toHaveCount(0)
  await picker.getByRole('button', { name: new RegExp(named('Dal')) }).first().click()
  const today = priyaPage.getByRole('region', { name: label })
  await expect(today.getByRole('link', { name: named('Dal') })).toBeVisible()
  await expect(today.getByRole('region', { name: 'Day total' })).toContainText(/[\d.]+ kcal/)

  // 6. The AI plans lunch for the rest of the week; the hand-picked dinner stays, ghee never appears.
  const panel = priyaPage.getByRole('region', { name: 'Plan with AI' })
  await expect(panel.getByText(/AI plans left today/)).toBeVisible()
  await panel.getByRole('checkbox', { name: 'Dinner' }).uncheck()
  await panel.getByRole('button', { name: 'Plan this week with AI' }).click()
  // One entry per planned lunch (every remaining day), the adapted breakfast and the dinner picked by hand. The page
  // shows one day at a time, so the week is read from the API.
  await expect.poll(async () => (await plannedNames(priyaPage)).length).toBe(daysLeftInWeek + 2)
  expect(await plannedNames(priyaPage)).not.toContain(named('Jeera rice'))
  await expect(today.getByRole('link', { name: named('Dal') })).toBeVisible()

  // 7. Asking again replaces the lunches, after a confirmation.
  const dialogs: string[] = []
  priyaPage.on('dialog', (dialog) => {
    dialogs.push(dialog.message())
    void dialog.accept()
  })
  await panel.getByRole('button', { name: 'Plan this week with AI' }).click()
  await expect.poll(() => dialogs.length).toBe(1)
  expect(dialogs[0]).toContain('replaces what is already planned')
  await expect.poll(async () => (await plannedNames(priyaPage)).length).toBe(daysLeftInWeek + 2)
  expect(await plannedNames(priyaPage)).not.toContain(named('Jeera rice'))

  // 8. The plan is private: Arjun, in the same family, sees an empty week, and so does the API.
  await arjunPage.goto('/plan')
  await expect(arjunPage.getByRole('button', { name: /^Add lunch on/ }).first()).toBeVisible()
  await expect(arjunPage.getByText('Nothing planned')).toHaveCount(4)
  await expect(arjunPage.getByRole('link', { name: new RegExp(run) })).toHaveCount(0)
  const arjunsWeek = (await (await arjunPage.request.get('/api/v1/me/meal-plan')).json()) as {
    days: { entries: unknown[] }[]
  }
  expect(arjunsWeek.days.flatMap((day) => day.entries)).toHaveLength(0)

  // The adapted recipe belongs to Priya alone: not by address for Arjun or the operator, not in any list.
  const mine = (await (await priyaPage.request.get('/api/v1/me/adaptations')).json()) as { id: string; name: string }[]
  expect(mine.map((recipe) => recipe.name)).toEqual([`${named('Jeera rice')} (adapted)`])
  expect((await arjunPage.request.get(`/api/v1/recipes/${mine[0]?.id}`)).status()).toBe(404)
  expect((await operatorPage.request.get(`/api/v1/recipes/${mine[0]?.id}`)).status()).toBe(404)
  expect((await operatorPage.request.get(`/api/v1/operator/recipes/${mine[0]?.id}`)).status()).toBe(404)
  const arjunsAdaptations = (await (await arjunPage.request.get('/api/v1/me/adaptations')).json()) as unknown[]
  expect(arjunsAdaptations).toHaveLength(0)
  const publicList = (await (await arjunPage.request.get(`/api/v1/recipes?q=${run}`)).json()) as { name: string }[]
  expect(publicList.map((recipe) => recipe.name)).not.toContain(`${named('Jeera rice')} (adapted)`)

  // 8b. The dashboard suggests recipes that fit her preferences: this run's cuisine only, never the ghee recipe. She
  // adds the first suggestion and it is in her plan.
  await priyaPage.goto('/')
  const suggestions = priyaPage.getByRole('region', { name: 'What should I eat next?' })
  await expect(suggestions.getByRole('listitem').first()).toBeVisible()
  await expect(suggestions.getByRole('link', { name: named('Jeera rice'), exact: true })).toHaveCount(0)
  const firstPick = suggestions.getByRole('listitem').first()
  const pickedName = (await firstPick.getByRole('link').first().innerText()).trim()
  expect(pickedName).toContain(run)
  await firstPick.getByRole('button', { name: /^Add to / }).click()
  await expect(firstPick.getByRole('status')).toContainText('Added to')
  expect(await plannedNames(priyaPage)).toContain(pickedName)
  // Arjun has not set preferences yet but his plan is his own: the suggestion did not touch it.
  expect(((await (await arjunPage.request.get('/api/v1/me/meal-plan')).json()) as { days: { entries: unknown[] }[] }).days.flatMap((day) => day.entries)).toHaveLength(0)

  // 9. Someone in no family has no plan at all.
  await signIn(alicePage, alice)
  await alicePage.goto('/plan')
  await expect(alicePage.getByText('You are not in a family yet')).toBeVisible()
  expect((await alicePage.request.get('/api/v1/me/meal-plan')).status()).toBe(404)
})
