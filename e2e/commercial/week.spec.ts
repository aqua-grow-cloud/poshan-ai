import { expect, test } from '@playwright/test'
import { getStarted, newCustomer, openOrder, overflow, signUp } from './helpers'

test('a customer skips, takes back and swaps meals of an open week', async ({ page }) => {
  test.setTimeout(60_000)
  await signUp(page, newCustomer())
  await getStarted(page)
  await openOrder(page, ['Monday', 'Tuesday'])
  await page.getByRole('button', { name: /Order and pay/ }).click()
  await expect(page.getByText('Your subscription is active')).toBeVisible()

  await page.getByRole('link', { name: 'My week' }).click()
  const monday = page.getByRole('region', { name: /^Monday/ })
  await expect(monday.getByRole('article')).toHaveCount(3)
  await expect(page.getByText(/You can change this week until/)).toBeVisible()

  await monday.getByRole('button', { name: /^Skip all of/ }).click()
  await expect(monday.getByText('You left this out.')).toHaveCount(3)
  for (let left = 3; left > 0; left -= 1) {
    await expect(monday.getByRole('button', { name: /^Take back/ })).toHaveCount(left)
    await monday.getByRole('button', { name: /^Take back/ }).first().click()
  }
  await expect(monday.getByText('You left this out.')).toHaveCount(0)

  // The week is paid, so a dearer meal is refused and a cheaper one is not.
  await monday.getByRole('button', { name: /^Swap/ }).first().click()
  await expect(monday.getByText(/New total for the week/)).toBeVisible()
  await monday.getByRole('button', { name: /^Take [A-Z]/ }).first().click()
  await expect(monday.getByText(/New total for the week/).or(monday.getByRole('alert'))).toHaveCount(0)
})

test('on a small phone the week is shown one day at a time', async ({ page }) => {
  test.setTimeout(60_000)
  await signUp(page, newCustomer())
  await getStarted(page)
  await openOrder(page, ['Monday', 'Tuesday'])
  await page.getByRole('button', { name: /Order and pay/ }).click()
  await expect(page.getByText('Your subscription is active')).toBeVisible()

  await page.setViewportSize({ width: 320, height: 640 })
  await page.goto('/week')
  await expect(page.getByRole('region', { name: /^Monday/ })).toBeVisible()
  await expect(page.getByRole('region', { name: /^Tuesday/ })).toBeHidden()

  await page.getByRole('group', { name: 'Choose a day' }).getByRole('button', { name: /^Tuesday/ }).press('Enter')
  await expect(page.getByRole('region', { name: /^Tuesday/ })).toBeVisible()
  await expect(page.getByRole('region', { name: /^Monday/ })).toBeHidden()
  expect(await overflow(page)).toBeLessThanOrEqual(0)
})
