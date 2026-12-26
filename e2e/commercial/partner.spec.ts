import { expect, test } from '@playwright/test'
import { signIn } from '../tests/helpers'
import { operator } from '../tests/users'
import { newCustomer, overflow, signUp } from './helpers'

const PDF = { name: 'paper.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.4 sample') }

test('a delivery company applies, is approved and says when it drives', async ({ page, browser }) => {
  test.setTimeout(120_000)
  const owner = newCustomer()
  const company = `Bikes ${Date.now().toString(36)}`
  await page.goto('/sign-up')
  await signUp(page, owner)
  await page.goto('/partner/apply')
  await page.getByRole('radio', { name: /Delivery company/ }).check()
  await page.getByLabel('Name of the organisation').fill(company)
  await page.getByLabel('Country').selectOption('Germany')
  await page.getByRole('button', { name: 'Apply' }).click()

  await expect(page.getByRole('heading', { level: 1, name: 'Approval' })).toBeVisible()
  await page.getByLabel('Legal name').fill(`${company} GmbH`)
  await page.getByLabel('Tax number').fill('99/123/45678')
  await page.getByLabel('IBAN').fill('DE89370400440532013000') // the well-known example number
  await page.getByLabel('We transport food in insulated boxes.').check()
  await page.getByRole('button', { name: 'Save details' }).click()
  await expect(page.getByText('•••• 3000')).toBeVisible()
  for (const kind of ['Proof of identity', 'Liability insurance', 'Proof of cooling equipment']) {
    await page.getByLabel('Kind of document').selectOption(kind)
    await page.getByLabel('Issued on').fill('2026-01-01')
    await page.getByLabel('File', { exact: true }).setInputFiles(PDF)
    await page.getByRole('button', { name: 'Upload', exact: true }).click()
    await expect(page.getByRole('listitem').filter({ hasText: `${kind}: paper.pdf` })).toBeVisible()
  }
  await page.setViewportSize({ width: 320, height: 640 })
  expect(await overflow(page)).toBeLessThanOrEqual(0)
  await page.getByLabel('I accept the partner terms.').check()
  await page.getByRole('button', { name: 'Send for approval' }).click()
  await expect(page.getByText('Being checked')).toBeVisible()

  const office = await (await browser.newContext()).newPage()
  await signIn(office, operator)
  await office.getByRole('navigation', { name: 'Work' }).getByRole('link', { name: 'Partners' }).click()
  const check = office.getByRole('group', { name: company })
  const download = office.waitForEvent('download')
  await check.getByRole('link', { name: 'paper.pdf' }).first().click()
  expect((await download).suggestedFilename()).toBe('paper.pdf')
  const nextYear = `${new Date().getFullYear() + 1}-12-31`
  for (const [index, kind] of ['Proof of identity', 'Liability insurance', 'Proof of cooling equipment'].entries()) {
    await check.getByLabel('Valid until').nth(index).fill(nextYear)
    await check.getByRole('button', { name: `${kind} is fine` }).click()
    await expect(check.getByText(/^Checked/)).toHaveCount(index + 1)
  }
  await check.getByLabel('Reason').fill('All papers are in order.')
  await check.getByRole('button', { name: 'Decide' }).click()
  await expect(check).toHaveCount(0)

  await page.reload()
  await expect(page.getByText('Approved')).toBeVisible()
  await page.getByRole('link', { name: 'Delivery times' }).click()
  const monday = page.getByRole('checkbox', { name: 'Monday, In the morning' }).first()
  await monday.check()
  expect(await overflow(page)).toBeLessThanOrEqual(0)
  await page.getByRole('button', { name: 'Save' }).click()
  await expect(page.getByText('Saved.')).toBeVisible()
  await page.reload()
  await expect(monday).toBeChecked()
})

test('an Indian company enters an account number and an IFSC instead of an IBAN', async ({ page }) => {
  test.setTimeout(60_000)
  await page.goto('/sign-up')
  await signUp(page, newCustomer())
  await page.goto('/partner/apply')
  await page.getByRole('radio', { name: /Delivery company/ }).check()
  await page.getByLabel('Name of the organisation').fill(`Riders ${Date.now().toString(36)}`)
  await page.getByLabel('Country').selectOption('IN') // its name says that it is not open yet
  await page.getByRole('button', { name: 'Apply' }).click()

  await page.getByLabel('Legal name').fill('Sample Riders')
  await page.getByLabel('PAN').fill('AAPFU0939F')
  await page.getByLabel('GSTIN').fill('36AAPFU0939F1ZV')
  await page.getByLabel('Account number', { exact: true }).fill('001234567890')
  await page.getByLabel('Account number again').fill('001234567890')
  await page.getByLabel('IFSC').fill('SBIN0001234')
  await expect(page.getByLabel('IBAN')).toHaveCount(0)
  await page.getByRole('button', { name: 'Save details' }).click()

  await expect(page.getByText('•••• 7890')).toBeVisible()
  await expect(page.getByText('SBIN0001234', { exact: true })).toBeVisible()
  await expect(page.getByText('36AAPFU0939F1ZV', { exact: true })).toBeVisible()
  await page.setViewportSize({ width: 320, height: 640 })
  expect(await overflow(page)).toBeLessThanOrEqual(0)
})
