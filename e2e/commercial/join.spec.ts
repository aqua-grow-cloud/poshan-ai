import { expect, test } from '@playwright/test'
import { getStarted, newCustomer, overflow, signUp } from './helpers'

test('a visitor chooses a plan, creates an account and gets ready to order', async ({ page }) => {
  test.setTimeout(60_000)
  await page.goto('/discover')
  await page.getByRole('article', { name: 'Sample week: vegetarian' }).getByRole('link').click()
  await page.getByRole('button', { name: 'Choose this plan' }).click()
  await expect(page).toHaveURL(/\/sign-up$/)

  await signUp(page, newCustomer())
  await expect(page.getByRole('heading', { name: 'Getting started' })).toBeVisible()
  await getStarted(page)

  await expect(page.getByRole('link', { name: 'Continue with Sample week: vegetarian' })).toBeVisible()
  await page.goto('/account')
  await expect(page.getByRole('region', { name: 'Delivery address' })).toContainText('Herdweg 12')
})

test('an unusable link explains itself, and the token leaves the address bar', async ({ page }) => {
  await page.goto('/verify-email#not-a-token')

  await expect(page.getByRole('alert')).toContainText('We could not confirm your email address')
  expect(new URL(page.url()).hash).toBe('')
})

test('the sign-up form works with the keyboard and fits a small phone', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 })
  await page.goto('/sign-up')
  await page.getByLabel('First name').focus()
  await page.keyboard.type('Carla')
  await page.keyboard.press('Enter')

  await expect(page.getByLabel('Last name')).toBeFocused()
  await expect(page.getByText('Enter your last name.')).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)
})
