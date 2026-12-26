import { expect, type Page } from '@playwright/test'
import type { Caller } from './helpers'

type Delivered = {
  staff: Page
  customer: Caller
  /** The day of the delivery, in an area. */
  areaId: string
  day: string
  boxCode: string
}

const weekday = (day: string) =>
  new Intl.DateTimeFormat('en-GB', { timeZone: 'UTC', weekday: 'long', day: 'numeric', month: 'long' }).format(
    new Date(`${day}T00:00:00Z`),
  )

/** The delivered meals appear in the figures, and each number leads to its meals. */
async function figures({ staff, areaId, day }: Delivered) {
  await staff.goto(`/staff/figures?area=${areaId}&week=${day}`)
  const name = `${weekday(day)}: Delivered`
  const delivered = staff.getByRole('button', { name: new RegExp(`^${name}: \\d+$`) })
  const count = Number(await delivered.innerText())
  expect(count).toBeGreaterThanOrEqual(4)
  await delivered.click()
  await expect(staff.getByRole('region', { name }).getByRole('listitem')).toHaveCount(count)
}

/** A customer complains about a delivered meal, staff send half of the price back, and the customer reads the answer. */
async function complaint({ staff, customer, day }: Delivered) {
  const what = `It was cold ${Date.now().toString(36)}`
  const { page } = customer
  await page.goto(`/week?week=${day}`)
  await page.getByRole('button', { name: /^Report a problem with/ }).first().click()
  await page.getByLabel('What was wrong?').fill(what)
  await page.getByRole('button', { name: 'Send', exact: true }).click()
  await expect(page.getByText('You reported a problem. We are looking into it.')).toBeVisible()

  await staff.goto('/staff/support')
  const form = staff.getByRole('form').filter({ hasText: what })
  await form.getByLabel('How much of the price goes back?').selectOption('Half')
  await form.getByLabel('Answer to the customer').fill('We are sorry.')
  await form.getByRole('button', { name: 'Send the answer' }).click()
  await expect(form).toHaveCount(0)

  await page.reload()
  await expect(page.getByText('We are sorry. We refund 50 % of the price.')).toBeVisible()
}

/** From the box to a lot in it, and from the lot back to the customer. Nothing is recalled: others need the food. */
async function trace({ staff, customer, boxCode }: Delivered) {
  await staff.goto('/staff/recall')
  await staff.getByLabel('Code of the box').fill(boxCode)
  await staff.getByRole('button', { name: 'Find the box' }).click()
  await expect(staff.getByText(customer.email).first()).toBeVisible()
  await staff.getByRole('button', { name: /^Follow .*, lot L-1$/ }).first().click()
  await expect(staff.getByRole('heading', { name: /, lot L-1$/ })).toBeVisible()
  await expect(staff.getByText(customer.email).first()).toBeVisible()
  await expect(staff.getByRole('button', { name: 'Recall', exact: true })).toBeDisabled()
}

export async function handleWhatCameAfter(delivered: Delivered) {
  await figures(delivered)
  await complaint(delivered)
  await trace(delivered)
}
