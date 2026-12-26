import { expect, test } from '@playwright/test'
import { signIn } from '../tests/helpers'
import { overflow } from './helpers'
import { alice, operator } from '../tests/users'

test('a visitor sees the public home page and what works without an account', async ({ page }) => {
  await page.goto('/')

  await expect(page.getByRole('heading', { level: 1 })).toHaveText('A week of meals, cooked and delivered near you')
  await expect(page.getByRole('navigation', { name: 'Main' }).getByRole('link')).toHaveText(['Discover', 'Create account'])
  await page.getByRole('link', { name: 'Discover plans' }).click()
  await expect(page.getByRole('heading', { name: 'Discover' })).toBeVisible()

  await page.goto('/week')
  await expect(page.getByRole('heading', { name: 'Please sign in' })).toBeVisible()
})

test('the legal pages are one click away, each for its country, and say that they are drafts', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 })
  await page.goto('/')
  await page.getByRole('navigation', { name: 'Legal' }).getByRole('link', { name: 'Terms' }).click()
  await expect(page.getByRole('heading', { name: 'Terms: Germany' })).toBeVisible()
  await expect(page.getByText('This is a draft.')).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)

  // India is not open yet, but its texts can be checked.
  await page.goto('/privacy?country=IN')
  await expect(page.getByRole('heading', { name: 'Privacy: India' })).toBeVisible()
  await expect(page.getByText(/Data Protection Board of India/)).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)

  await page.getByRole('navigation', { name: 'Legal' }).getByRole('link', { name: 'Company details' }).click()
  await expect(page.getByText('Contact for complaints', { exact: true })).toBeVisible()
})

test('a customer signs in, moves through the menu with the keyboard and sees their account', async ({ page }) => {
  await signIn(page, alice)
  // Alice also works for sample companies, so she chooses where to go first.
  await page.getByRole('link', { name: 'My meals' }).click()
  await expect(page.getByRole('heading', { name: 'My week' })).toBeVisible()

  const menu = page.getByRole('navigation', { name: 'Main' })
  await menu.getByRole('link', { name: 'My week' }).focus()
  for (const name of ['Discover', 'Subscription', 'Account']) {
    await page.keyboard.press('Tab')
    await expect(menu.getByRole('link', { name })).toBeFocused()
  }
  await page.keyboard.press('Enter')

  await expect(page.getByRole('heading', { name: 'Account' })).toBeVisible()
  await expect(page.getByRole('main').getByText(alice.email)).toBeVisible()
  // The sample data confirmed this address through the link in the mail.
  await expect(page.getByText('Confirmed', { exact: true })).toBeVisible()
})

test('nothing is wider than a small phone', async ({ page }) => {
  await page.setViewportSize({ width: 320, height: 640 })

  await page.goto('/')
  await expect(page.getByRole('heading', { level: 1 })).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)

  await signIn(page, alice)
  await expect(page.getByRole('list', { name: 'Your areas' })).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)
  await page.getByRole('link', { name: 'My meals' }).click()
  await expect(page.getByRole('heading', { name: 'My week' })).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)
  await page.getByRole('link', { name: 'Account' }).click()
  await expect(page.getByRole('heading', { name: 'Account' })).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)
})

test('the operator starts in the staff area', async ({ page }) => {
  await signIn(page, operator)

  await expect(page.getByRole('heading', { name: 'Platform staff' })).toBeVisible()
})

test('anybody can read the sample plan and its meals', async ({ request }) => {
  const plans = (await (await request.get('/api/v1/menu/plans?market=DE&postcode=70173')).json()) as { name: string }[]

  expect(plans.map((plan) => plan.name)).toContain('Sample week: vegetarian')
})
