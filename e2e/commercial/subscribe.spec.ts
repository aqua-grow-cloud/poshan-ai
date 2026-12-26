import { expect, test } from '@playwright/test'
import { getStarted, newCustomer, openOrder, overflow, signUp } from './helpers'

test('a customer orders a week, solves a conflict and pays', async ({ page }) => {
  test.setTimeout(60_000)
  await signUp(page, newCustomer())
  await getStarted(page)
  await openOrder(page, ['Monday', 'Tuesday'])
  await expect(page.getByText(/renews every week/)).toBeVisible()

  // Whoever takes only midday deliveries gets no breakfast in time.
  await page.getByRole('checkbox', { name: 'At midday' }).check()
  await page.getByRole('checkbox', { name: 'The evening before' }).uncheck()
  await expect(page.getByText(/2 meals do not fit/)).toBeVisible()
  await expect(page.getByRole('button', { name: /Order and pay/ })).toBeDisabled()
  await page.getByRole('button', { name: 'Leave out all of them' }).click()

  const pay = page.getByRole('button', { name: /Order and pay/ })
  await expect(pay).toBeEnabled()
  await page.setViewportSize({ width: 320, height: 640 })
  expect(await overflow(page)).toBeLessThanOrEqual(0)
  await pay.click()

  await expect(page.getByText('Your subscription is active')).toBeVisible()
  await expect(page.getByRole('region', { name: 'Details' })).toContainText('Monday, Tuesday')
  expect(await overflow(page)).toBeLessThanOrEqual(0)
})

test('a refused card can be replaced, and the bank can confirm a payment', async ({ page }) => {
  test.setTimeout(60_000)
  await signUp(page, newCustomer())
  await getStarted(page)
  await openOrder(page, ['Monday'])
  await page.getByRole('radio', { name: 'Test card that is refused' }).check()
  await page.getByRole('button', { name: /Order and pay/ }).click()
  await expect(page.getByText('Your payment was refused')).toBeVisible()

  await page.getByRole('radio', { name: 'Test card that asks my bank first' }).check()
  await page.getByRole('button', { name: 'Pay with this card' }).click()
  await page.getByRole('button', { name: 'Confirm payment' }).click()

  await expect(page.getByText('Your subscription is active')).toBeVisible()
})
