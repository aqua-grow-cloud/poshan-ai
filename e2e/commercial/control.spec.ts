import { expect, test } from '@playwright/test'
import { signIn } from '../tests/helpers'
import { bob, operator } from '../tests/users'
import { overflow, signedIn } from './helpers'

type Organisation = { id: string; name: string }

test('a partner disagrees with a deduction and finance takes it back', async ({ page, browser }) => {
  const partner = await signedIn(browser, bob)
  const company = (await partner.get<Organisation[]>('/organisations')).find((item) => item.name === 'Sample Kitchens')
  const reason = `Lost cooling box ${Date.now().toString(36)}`

  await signIn(page, operator)
  await page.getByRole('navigation', { name: 'Work' }).getByRole('link', { name: 'Partner pay' }).click()
  await page.getByLabel('Partner', { exact: true }).selectOption('Sample Kitchens')
  const deduction = page.getByRole('form', { name: 'Take something off' })
  await deduction.getByLabel('Amount to take off in EUR').fill('8.95')
  await deduction.getByLabel('Reason').fill(reason)
  await deduction.getByRole('button', { name: 'Take it off' }).click()
  await expect(page.getByRole('listitem').filter({ hasText: reason }).getByText('-€8.95')).toBeVisible()

  const theirs = partner.page
  await theirs.goto(`/work/${company?.id}/pay`)
  const line = theirs.getByRole('listitem').filter({ hasText: reason })
  await line.getByRole('button', { name: /^I disagree/ }).click()
  await line.getByLabel('What is wrong?').fill('We gave it back')
  await line.getByRole('button', { name: 'Send' }).click()
  await expect(line.getByText('Not agreed yet: We gave it back')).toBeVisible()

  await page.reload()
  const dispute = page.getByRole('form', { name: reason })
  await dispute.getByLabel('Amount to take off in EUR').fill('0')
  await dispute.getByLabel('Answer').fill('We found it')
  await dispute.getByRole('button', { name: 'Decide' }).click()
  await expect(dispute).toHaveCount(0)

  await theirs.reload()
  await expect(line.getByText('€0.00')).toBeVisible()
  await expect(line.getByText('Our answer: We found it')).toBeVisible()
})

test('every step of staff can be found again in the audit log', async ({ page }) => {
  await signIn(page, operator)
  await page.getByRole('navigation', { name: 'Work' }).getByRole('link', { name: 'Audit log' }).click()
  await page.getByRole('button', { name: 'Search', exact: true }).click()
  const entries = page.getByRole('main').getByRole('listitem')
  await expect(entries.first()).toBeVisible()
  // The search before is an entry now.
  await page.getByLabel('Action').fill('Audit searched')
  await page.getByRole('button', { name: 'Search', exact: true }).click()
  await expect(entries.first().getByText('Audit searched')).toBeVisible()
  await entries.first().getByRole('button').first().click()
  // Searches are recorded for good, so every run gives its own reason.
  const reason = `Test ${Date.now()}`
  await page.getByLabel('Why do you search?').fill(reason)
  await page.getByRole('button', { name: 'Search', exact: true }).click()
  await expect(page.getByText(`purpose: ${reason}`)).toHaveCount(0)
  await page.getByRole('button', { name: 'Search', exact: true }).click()
  await expect(page.getByText(`purpose: ${reason}`).first()).toBeVisible()
})

test('the pages for what goes wrong fit a narrow screen', async ({ page }) => {
  await signIn(page, operator)
  await page.setViewportSize({ width: 360, height: 740 })
  for (const [path, title] of [
    ['figures', 'Daily figures'],
    ['cases', 'Urgent cases'],
    ['support', 'Complaints and cancellations'],
    ['refunds', 'Refunds and open payments'],
    ['pay', 'Partner pay'],
    ['recall', 'Recalls'],
    ['audit', 'Audit log'],
  ]) {
    await page.goto(`/staff/${path}`)
    await expect(page.getByRole('heading', { level: 1, name: title ?? '' })).toBeVisible()
    await page.waitForLoadState('networkidle')
    expect(await overflow(page), path).toBeLessThanOrEqual(0)
  }
})
