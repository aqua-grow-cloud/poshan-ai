import { expect, test } from '@playwright/test'
import { signIn } from '../tests/helpers'
import { bob, operator } from '../tests/users'
import { type Id, invitationToken, moveClock, newCustomer, overflow, signedIn, signUp } from './helpers'

type Organisation = Id & { type: string; name: string }

test('a new colleague follows the invitation to their kitchen', async ({ page, browser }) => {
  test.setTimeout(90_000)
  const colleague = newCustomer()
  const owner = await signedIn(browser, bob)
  const team = (await owner.get<Organisation[]>('/organisations')).find((item) => item.type === 'KITCHEN')
  expect(team, 'Bob runs the sample kitchens').toBeTruthy()
  const path = `/organisations/${team?.id}`
  const [kitchen, other] = await owner.get<(Id & { name: string })[]>(`${path}/kitchens`)
  await owner.send('POST', `${path}/invitations`, {
    email: colleague.email,
    role: 'STAFF',
    mayAcceptWork: false,
    kitchenIds: [kitchen?.id],
  })
  const link = `/organisation-invitation#${await invitationToken(colleague.email)}`

  await page.goto(link)
  await expect(page.getByRole('heading', { name: 'You are invited to join a team' })).toBeVisible()
  expect(new URL(page.url()).hash).toBe('')
  // Signing up in the same tab: the invitation waits until the account is ready.
  await signUp(page, colleague)
  await page.getByRole('button', { name: 'Join the team' }).click()

  await expect(page.getByRole('heading', { level: 1, name: team?.name ?? '' })).toBeVisible()
  await expect(page.getByText(kitchen?.name ?? '', { exact: true })).toBeVisible()
  if (other) {
    await expect(page.getByText(other.name, { exact: true })).toHaveCount(0)
  }
  await page.getByRole('checkbox', { name: /hygiene instruction is valid/ }).check()
  await page.getByRole('button', { name: 'Confirm' }).click()
  await expect(page.getByRole('checkbox')).toHaveCount(0)
  await page.setViewportSize({ width: 320, height: 640 })
  expect(await overflow(page)).toBeLessThanOrEqual(0)

  await page.goto(link)
  await page.getByRole('button', { name: 'Join the team' }).click()
  await expect(page.getByRole('alert')).toContainText('not valid for your account')

  await page.getByRole('button', { name: 'Sign out' }).click()
})

test('the operator gives a permission and takes it away', async ({ page }) => {
  await signIn(page, operator)
  await expect(page.getByRole('heading', { name: 'Platform staff' })).toBeVisible()
  await page.getByRole('navigation', { name: 'Work' }).getByRole('link', { name: 'Staff permissions' }).click()
  await page.getByLabel('Email').fill(bob.email)
  await page.getByLabel('Permission', { exact: true }).selectOption('Audit')
  await page.getByRole('button', { name: 'Give permission' }).click()

  const remove = page.getByRole('button', { name: `Remove Audit from ${bob.name}` })
  await expect(remove).toBeVisible()
  await page.setViewportSize({ width: 320, height: 640 })
  expect(await overflow(page)).toBeLessThanOrEqual(0)
  await remove.click()
  await expect(remove).toHaveCount(0)
})

test('the clock of the development server can be moved and put back', async ({ browser }) => {
  const staff = await signedIn(browser, operator)
  const minutesAhead = async (at: Date | null) =>
    (Date.parse((await moveClock(staff, at)).now) - Date.now()) / 60_000
  try {
    // Only a little: the timed jobs run by this clock too, and other tests share the data.
    expect(await minutesAhead(new Date(Date.now() + 2 * 60_000))).toBeCloseTo(2, 0)
  } finally {
    expect(await minutesAhead(null)).toBeCloseTo(0, 0)
  }
})
