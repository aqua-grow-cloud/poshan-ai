import { expect, test } from '@playwright/test'
import { signIn } from '../tests/helpers'
import { alice, bob, operator } from '../tests/users'
import { Caller, type Id, overflow, signedIn } from './helpers'

type Organisation = Id & { name: string }

test('a recipe is reviewed, becomes a meal and gets its price', async ({ page, browser }) => {
  test.setTimeout(120_000)
  const author = await signedIn(browser, alice)
  const practice = (await author.get<Organisation[]>('/organisations')).find((item) => item.name === 'Sample Nutrition')
  const recipes = `/organisations/${practice?.id}/recipes`
  const [known] = await author.get<{ content: object }[]>(recipes)
  const name = `Dal ${Date.now().toString(36)}`
  const recipe = await author.send('POST', recipes, { ...known?.content, name })
  await author.send('POST', `/content/RECIPE/${recipe.id}/submission`)

  await signIn(page, operator)
  const menu = page.getByRole('navigation', { name: 'Work' })
  await menu.getByRole('link', { name: 'Content review' }).click()
  await page.getByRole('link', { name }).click()
  await expect(page.getByRole('heading', { level: 1, name })).toBeVisible()
  await expect(page.getByText(/gram Sample/).first()).toBeVisible()
  await page.setViewportSize({ width: 320, height: 640 })
  expect(await overflow(page)).toBeLessThanOrEqual(0)
  for (const box of await page.getByRole('checkbox').all()) {
    await box.check()
  }
  await page.getByRole('button', { name: 'Approve' }).click()
  await expect(page.getByRole('heading', { level: 1, name: 'Content review' })).toBeVisible()
  await expect(page.getByRole('link', { name })).toHaveCount(0)
  await author.send('POST', `/content/RECIPE/${recipe.id}/publication`, {})

  await menu.getByRole('link', { name: 'Meals' }).click()
  const form = page.getByRole('region', { name: 'New meal' })
  await form.getByLabel('Recipe').selectOption(name)
  await form.getByLabel('Country').selectOption('Germany')
  await form.getByLabel('Price in EUR').fill('9.35')
  await form.getByLabel('Packaging').fill('Reusable bowl')
  await form.getByLabel(/Sample Kitchen North/).check()
  await form.getByRole('button', { name: 'Create meal' }).click()
  const meal = page.getByRole('group', { name })
  await expect(meal.getByText(/€9\.35 · Not on sale/)).toBeVisible()
  await meal.getByRole('button', { name: 'Sell this meal' }).click()
  await expect(meal.getByText(/On sale/)).toBeVisible()
  await meal.getByRole('button', { name: 'Stop selling' }).click()
  await expect(meal.getByText(/Not on sale/)).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)
})

test('staff look after areas, rates and settings', async ({ page, browser }) => {
  await signIn(page, operator)
  const menu = page.getByRole('navigation', { name: 'Work' })
  await menu.getByRole('link', { name: 'Areas' }).click()
  const area = `Test area ${Date.now().toString(36)}`
  const postcode = `9${String(Date.now()).slice(-4)}`
  const form = page.getByRole('form', { name: 'New area' })
  await form.getByLabel('Name').fill(area)
  await form.getByLabel('Country').selectOption('Germany')
  await form.getByLabel('Postcodes').fill(postcode)
  await form.getByRole('button', { name: 'Create area' }).click()
  const card = page.getByRole('group', { name: area })
  await expect(card.getByText('Missing before it can open')).toBeVisible()
  await expect(card.getByRole('button', { name: 'Open for customers' })).toBeDisabled()
  await page.setViewportSize({ width: 320, height: 640 })
  expect(await overflow(page)).toBeLessThanOrEqual(0)

  const cook = await signedIn(browser, bob)
  const courier = (await cook.get<Organisation[]>('/organisations')).find((item) => item.name === 'Sample Couriers West')
  await menu.getByRole('link', { name: 'Partner rates' }).click()
  await page.getByLabel('Partner', { exact: true }).selectOption(courier?.name ?? '')
  await page.getByLabel('EUR per delivered box').fill('3.50')
  await page.getByLabel('From').fill(new Date().toISOString().slice(0, 10))
  await page.getByRole('button', { name: 'Set rate' }).click()
  await expect(page.getByText(/€3\.50 per delivered box/).first()).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)

  await menu.getByRole('link', { name: 'Settings' }).click()
  // The limit for refunds is an amount, so each country has its own.
  const refunds = page.getByRole('row', { name: /Refunds above this need a second person/ })
  await expect(refunds.getByText('Germany: €50.00').first()).toBeVisible()
  await expect(refunds.getByText('India: ₹1,000.00').first()).toBeVisible()
  await page.getByLabel('Setting', { exact: true }).selectOption('Longest pause in weeks')
  await page.getByLabel('New value').fill('9')
  await page.getByLabel('From').fill(`${new Date().getFullYear() + 1}-12-31`)
  await page.getByRole('button', { name: 'Propose' }).click()
  const change = page.getByRole('listitem').filter({ hasText: 'Longest pause in weeks' })
  await change.first().getByRole('button', { name: 'Approve' }).click()
  await expect(page.getByRole('alert')).toBeVisible() // the same person may not approve it
  expect(await overflow(page)).toBeLessThanOrEqual(0)

  const staff = new Caller(page, operator.email)
  await staff.send('POST', '/operator/permissions', { email: bob.email, permission: 'CONFIGURATION' })
  try {
    await cook.page.goto('/staff/settings')
    const waiting = cook.page.getByRole('listitem').filter({ hasText: 'Longest pause in weeks' })
    await expect(waiting.first()).toBeVisible()
    for (let left = await waiting.count(); left > 0; left -= 1) {
      await waiting.first().getByRole('button', { name: 'Refuse' }).click()
      await expect(waiting).toHaveCount(left - 1)
    }
  } finally {
    await staff.send('POST', '/operator/permissions/revoke', { email: bob.email, permission: 'CONFIGURATION' })
  }
})
