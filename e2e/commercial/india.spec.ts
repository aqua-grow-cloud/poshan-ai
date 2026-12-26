import { expect, test } from '@playwright/test'
import { newCustomer, signUp } from './helpers'

// Somebody whose device is in India sees India without choosing it.
test.use({ timezoneId: 'Asia/Kolkata', viewport: { width: 375, height: 812 } })

test('a customer in Chebrole signs up, orders in rupees and gets an Indian invoice', async ({ page }) => {
  test.setTimeout(90_000)
  await page.goto('/sign-up')
  await expect(page.getByRole('checkbox', { name: 'I accept the terms for India.' })).toBeVisible()
  await signUp(page, newCustomer())

  await page.goto('/start')
  await page.getByRole('button', { name: 'Save food wishes' }).click()
  await page.getByRole('checkbox', { name: /no food allergies/ }).check()
  await page.getByRole('button', { name: 'Confirm: no allergy' }).click()
  await page.getByLabel(/^Flat/).fill('Door 2-14')
  await page.getByLabel(/^(Street|Road|Area)/).fill('Temple Street')
  await page.getByLabel(/^(City|Town)/).fill('Chebrole')
  await page.getByLabel('PIN code').fill('534406')
  await page.getByLabel('State').selectOption('Andhra Pradesh')
  await page.getByLabel('Phone').fill('+91 90000 00002')
  await page.getByRole('button', { name: 'Save address' }).click()
  await expect(page.getByRole('heading', { name: 'You are ready' })).toBeVisible()

  await page.goto('/discover')
  await expect(page.getByRole('article', { name: 'Andhra week: vegetarian' })).toBeVisible()
  await page.getByRole('article', { name: 'Andhra week: with egg and chicken' }).getByRole('link').click()
  await page.getByRole('button', { name: 'Choose this plan' }).click()
  await expect(page.getByText(/at least 24 hours before/)).toBeVisible()
  // Its terms were accepted when signing up.
  await expect(page.getByRole('checkbox', { name: /accept the terms/ })).toHaveCount(0)
  await page.getByRole('button', { name: /Order and pay ₹/ }).click()

  await page.waitForURL(/\/subscription$/)
  await page.getByRole('link', { name: /IN-\d\d-\d\d-\d{7}/ }).click()
  await expect(page.getByText('Andhra Pradesh (37)')).toBeVisible()
  await expect(page.getByText(/CGST/).first()).toBeVisible()
  await expect(page.getByText(/SGST/).first()).toBeVisible()
})
