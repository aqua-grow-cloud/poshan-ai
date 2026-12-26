import { expect, test } from '@playwright/test'
import { overflow } from './helpers'

test('a visitor checks a postcode, compares plans and looks into a meal', async ({ page }) => {
  await page.goto('/discover')
  await page.getByLabel('Your postcode').fill('70173')
  await page.getByRole('button', { name: 'Check' }).click()
  await expect(page.getByText('We deliver to 70173.')).toBeVisible()

  const card = page.getByRole('article', { name: 'Sample week: vegetarian' })
  await expect(card.getByText('21 meals')).toBeVisible()
  await card.getByRole('link').click()
  await expect(page.getByRole('region', { name: 'Sunday' })).toBeVisible()

  await page.getByRole('region', { name: 'Monday' }).getByRole('link').first().click()
  await expect(page.getByRole('region', { name: 'Allergens' })).toContainText('Traces are possible')
  await expect(page.getByRole('table', { name: /Nutrition/ })).toContainText('kcal')
})

test('where nobody delivers yet no plan is offered', async ({ page }) => {
  await page.goto('/discover?postcode=99999')

  await expect(page.getByText('We do not deliver to 99999 yet.')).toBeVisible()
  await expect(page.getByRole('article')).toHaveCount(0)
})

test('meals can be filtered by allergen', async ({ page }) => {
  await page.goto('/discover/meals')
  await expect(page.getByRole('link', { name: 'Oats with yoghurt' })).toBeVisible()

  await page.getByText('Leave out allergens').click()
  await page.getByRole('checkbox', { name: 'Milk' }).check()

  await expect(page.getByRole('link', { name: 'Oats with yoghurt' })).toHaveCount(0)
  await expect(page.getByRole('link', { name: 'Lentil stew' })).toBeVisible()
})

test('the discover pages fit a small phone', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 })
  await page.goto('/discover')
  await expect(page.getByRole('article').first()).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)

  await page.getByRole('article').first().getByRole('link').click()
  await expect(page.getByRole('region', { name: 'Monday' })).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)

  await page.goto('/discover/meals')
  await page.getByText('Leave out allergens').click()
  await expect(page.getByRole('link', { name: 'Lentil stew' })).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)
})
