import { expect, test } from '@playwright/test'
import { signIn } from './helpers'
import { alice, operator } from './users'

// Fresh names for every run, so the test can run again against the same development stack.
const run = Date.now().toString(36)
const name = (base: string) => `${base} ${run}`
// Import keys are lower-case words joined by dashes.
const key = (base: string) => `${base.toLowerCase().replaceAll(' ', '-')}-${run}`

const per100g = (ref: string, kcal: number, protein: number, carbs: number, fat: number, fibre: number | null) => ({
  sourceName: 'TEST-ONLY',
  sourceVersion: '0',
  sourceRecordRef: `${ref}-${run}`,
  kcal,
  proteinG: protein,
  carbsG: carbs,
  fatG: fat,
  fibreG: fibre,
})

const ingredient = (base: string, diet: string, composition: object, allergens: string[] = []) => ({
  key: key(base),
  name: name(base),
  purchaseChannel: 'SUPERMARKET',
  groceryCategory: 'test',
  dietClass: diet,
  allergens,
  composition,
})

const line = (base: string, quantityG: number) => ({ ingredientKey: key(base), quantityG, estimated: false })

const recipe = (base: string, lines: object[]) => ({
  key: key(base),
  name: name(base),
  description: 'A test recipe with invented numbers.',
  cuisine: 'North Indian',
  prepMinutes: 5,
  cookMinutes: 20,
  difficulty: 'EASY',
  servings: 2,
  ingredients: lines,
  steps: ['Cook it.'],
})

// Invented, test-only numbers. Calories are calculated from the macros, not taken from the file's kcal:
// 160 g rice (7 g protein, 78 g carbs, 0.6 g fat per 100 g) + 15 g ghee (100 g fat per 100 g)
// = 44.8 + 499.2 + 143.64 = 687.64 kcal, 343.8 per serving.
// Ghee has no fibre value, so fibre must show as not available, never as zero.
const catalogueFile = (extraRecipes: object[] = []) =>
  Buffer.from(
    JSON.stringify({
      formatVersion: 1,
      sources: [{ name: 'TEST-ONLY', version: '0', licence: 'Invented values for automated tests.' }],
      ingredients: [
        ingredient('Rice', 'VEGAN', per100g('R', 350, 7, 78, 0.6, 1.2)),
        ingredient('Ghee', 'VEGETARIAN', per100g('G', 900, 0, 0, 100, null), ['MILK']),
      ],
      recipes: [
        recipe('Jeera rice', [line('Rice', 160), line('Ghee', 15)]),
        recipe('Unfinished stew', [line('Rice', 100)]),
        ...extraRecipes,
      ],
    }),
  )

test('the operator imports and publishes a recipe, and a family sees only what is published', async ({ browser }) => {
  const operatorPage = await (await browser.newContext()).newPage()
  const aliceBrowser = await browser.newContext()
  const alicePage = await aliceBrowser.newPage()
  const published = name('Jeera rice')
  const draft = name('Unfinished stew')
  // The status badge next to the recipe's title (ingredient lines carry their own badges).
  const recipeStatus = (status: string) =>
    operatorPage.getByRole('heading', { name: published }).locator('xpath=..').getByText(status, { exact: true })

  // 1. A file that refers to an ingredient nobody defines is refused whole, with the reason.
  await signIn(operatorPage, operator)
  await operatorPage.goto('/operator/catalogue')
  const upload = operatorPage.getByLabel('Catalogue file (.json)')
  await upload.setInputFiles({
    name: 'bad.json',
    mimeType: 'application/json',
    buffer: catalogueFile([recipe('Broken', [line('Missing', 10)])]),
  })
  await expect(operatorPage.getByRole('alert')).toContainText('Nothing was imported')
  await expect(operatorPage.getByRole('alert')).toContainText(`'${key('Missing')}'`)
  await expect(operatorPage.getByRole('link', { name: new RegExp(published) })).toHaveCount(0)

  // 2. The good file arrives as drafts.
  await upload.setInputFiles({ name: 'catalogue.json', mimeType: 'application/json', buffer: catalogueFile() })
  await expect(operatorPage.getByRole('status').filter({ hasText: 'Imported:' })).toContainText('2 ingredients created')
  await expect(operatorPage.getByRole('link', { name: new RegExp(published) })).toBeVisible()

  // 3. Nothing is visible to a family while it is a draft, not even by its address.
  const operatorRecipes = await operatorPage.request.get('/api/v1/operator/recipes')
  const recipes = (await operatorRecipes.json()) as { id: string; name: string }[]
  const publishedId = recipes.find((item) => item.name === published)?.id
  const draftId = recipes.find((item) => item.name === draft)?.id
  expect(publishedId).toBeTruthy()
  expect(draftId).toBeTruthy()

  await signIn(alicePage, alice)
  await alicePage.goto('/recipes')
  await alicePage.getByLabel('Name').fill(run)
  await expect(alicePage.getByText('No recipes are published yet.').or(alicePage.getByText('Try fewer or different filters.'))).toBeVisible()
  expect((await alicePage.request.get(`/api/v1/recipes/${publishedId}`)).status()).toBe(404)

  // 4. A recipe cannot be published before its ingredients are.
  await operatorPage.goto(`/operator/recipes/${publishedId}`)
  await expect(operatorPage.getByText(/cannot be published yet/).first()).toBeVisible()
  await operatorPage.getByRole('button', { name: 'Mark as reviewed' }).click()
  await operatorPage.getByRole('button', { name: 'Publish' }).click()
  await expect(operatorPage.getByRole('alert')).toContainText('Publish the ingredients first')

  // 5. Ingredients first (with their source and the missing fibre visible), then the recipe.
  for (const base of ['Rice', 'Ghee']) {
    await operatorPage.goto(`/operator/recipes/${publishedId}`)
    await operatorPage.getByRole('link', { name: name(base), exact: true }).click()
    await expect(operatorPage.getByText(/Source: TEST-ONLY 0/)).toBeVisible()
    if (base === 'Ghee') {
      await expect(operatorPage.getByRole('row', { name: /Fibre/ })).toContainText('Missing')
    }
    await operatorPage.getByRole('button', { name: 'Mark as reviewed' }).click()
    await operatorPage.getByRole('button', { name: 'Publish' }).click()
    await expect(operatorPage.getByText('Published', { exact: true })).toBeVisible()
  }
  await operatorPage.goto(`/operator/recipes/${publishedId}`)
  await operatorPage.getByRole('button', { name: 'Publish' }).click()
  await expect(recipeStatus('Published')).toBeVisible()
  await expect(operatorPage.getByText(/· vegetarian/)).toBeVisible()

  // 6. The family now finds exactly that recipe, with computed nutrition, and not the unpublished one.
  await alicePage.goto('/recipes')
  await alicePage.getByLabel('Name').fill(run)
  await expect(alicePage.getByRole('link', { name: new RegExp(published) })).toContainText('343.8 kcal per serving')
  await expect(alicePage.getByRole('link', { name: new RegExp(draft) })).toHaveCount(0)
  await alicePage.getByRole('link', { name: new RegExp(published) }).click()
  const nutrition = alicePage.getByRole('region', { name: 'Nutrition' })
  await expect(nutrition.getByRole('row', { name: /Energy/ })).toContainText('343.8 kcal')
  await expect(nutrition.getByRole('row', { name: /Energy/ })).toContainText('687.6 kcal')
  await expect(nutrition.getByRole('row', { name: /Fibre/ })).toContainText('Not available')
  await expect(alicePage.getByText(/Contains: milk/)).toContainText('no promise about allergy safety')
  expect((await alicePage.request.get(`/api/v1/recipes/${draftId}`)).status()).toBe(404)

  // 7. Sending the recipe back to draft withdraws it from families.
  await operatorPage.getByRole('button', { name: 'Send back to draft' }).click()
  await expect(recipeStatus('Draft')).toBeVisible()
  await alicePage.reload()
  await expect(alicePage.getByText('This recipe is not available')).toBeVisible()
})
