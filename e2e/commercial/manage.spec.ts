import { expect, type Page, test } from '@playwright/test'
import { getStarted, newCustomer, openOrder, overflow, signUp } from './helpers'

/** A new customer with a paid subscription; ends on the subscription page. */
async function subscribed(page: Page) {
  const who = newCustomer()
  await signUp(page, who)
  await getStarted(page)
  await openOrder(page, ['Monday'])
  await page.getByRole('button', { name: /Order and pay/ }).click()
  await expect(page.getByText('Your subscription is active')).toBeVisible()
  await page.goto('/subscription')
  return who
}

test('a customer pauses, ends the pause, changes the card, reads the invoice and cancels', async ({ page }) => {
  test.setTimeout(60_000)
  await subscribed(page)
  await page.setViewportSize({ width: 320, height: 640 })

  await page.getByRole('button', { name: 'Pause', exact: true }).press('Enter')
  await page.getByLabel('How long').selectOption('2')
  await expect(page.getByText(/Meals come again from/)).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)
  await page.getByRole('button', { name: 'Pause now' }).click()
  await expect(page.getByText('Your subscription is paused')).toBeVisible()
  await page.getByRole('button', { name: 'End the pause' }).click()
  await expect(page.getByText('Your subscription is active')).toBeVisible()

  await page.getByRole('button', { name: 'Change card' }).click()
  await page.getByRole('button', { name: 'Use this card' }).click()
  await expect(page.getByText('We use this card from the next payment on.')).toBeVisible()

  await page.getByRole('region', { name: 'Invoices' }).getByRole('link', { name: /^Invoice/ }).first().click()
  await expect(page.getByRole('heading', { name: /^Invoice/ })).toBeVisible()
  expect(await overflow(page)).toBeLessThanOrEqual(0)
  await page.goBack()

  await page.getByRole('button', { name: 'Cancel subscription' }).click()
  await page.getByRole('button', { name: 'Cancel now' }).click()
  await expect(page.getByText('Your subscription is cancelled and ends soon')).toBeVisible()
  await expect(page.getByRole('region', { name: 'Details' })).toContainText('Last day')
  expect(await overflow(page)).toBeLessThanOrEqual(0)
})

test('a contract can be cancelled without signing in, with a confirmation to keep', async ({ page, browser }) => {
  test.setTimeout(60_000)
  const who = await subscribed(page)
  const details = await page.getByRole('region', { name: 'Details' }).innerText()
  const contractNo = /Contract number\s+(\S+)/.exec(details)?.[1] ?? ''
  expect(contractNo).not.toBe('')

  const visitor = await (await browser.newContext({ viewport: { width: 320, height: 640 } })).newPage()
  await visitor.goto('/')
  await visitor.getByRole('link', { name: 'Cancel contracts here' }).click()
  await visitor.getByLabel('Name', { exact: true }).fill(`${who.firstName} ${who.lastName}`)
  await visitor.getByLabel('Email').fill(who.email)
  await visitor.getByLabel('Contract number').fill(contractNo)
  await visitor.getByRole('button', { name: 'Cancel now' }).click()
  await expect(visitor.getByRole('heading', { name: 'We have received your cancellation' })).toBeVisible()
  await expect(visitor.getByText(/Your contract ends on/)).toBeVisible()
  expect(await overflow(visitor)).toBeLessThanOrEqual(0)
  const download = visitor.waitForEvent('download')
  await visitor.getByRole('button', { name: 'Save confirmation' }).click()
  expect((await download).suggestedFilename()).toBe('cancellation.txt')
  await visitor.context().close()

  await page.reload()
  await expect(page.getByText('Your subscription is cancelled and ends soon')).toBeVisible()
})

test('a reported allergy ends the subscription at once', async ({ page }) => {
  test.setTimeout(60_000)
  await subscribed(page)
  await page.getByRole('link', { name: 'Report an allergy' }).click()
  await page.getByRole('button', { name: 'Report an allergy' }).click()
  await page.getByRole('button', { name: 'Stop all meals now' }).click()
  await expect(page.getByText('We have stopped all your meals.')).toBeVisible()
  await expect(page.getByText(/You have not confirmed that nobody has an allergy/)).toBeVisible()

  // The server ends the subscription right after the report.
  await expect(async () => {
    await page.goto('/subscription')
    await expect(page.getByText('Your subscription is active')).toBeHidden({ timeout: 1_000 })
    await expect(page.getByRole('region', { name: 'Invoices' })).toBeVisible({ timeout: 1_000 })
    await expect(page.getByRole('region', { name: 'Details' })).toBeHidden({ timeout: 1_000 })
  }).toPass({ timeout: 15_000 })
})
