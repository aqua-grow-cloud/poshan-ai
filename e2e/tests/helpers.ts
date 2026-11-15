import { expect, type Page } from '@playwright/test'

export const keycloakLogin = /\/realms\/poshan\/protocol\/openid-connect\/auth/

export async function signIn(page: Page, user: { email: string; password: string }) {
  await page.goto('/')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page).toHaveURL(keycloakLogin)
  await page.locator('#username').fill(user.email)
  await page.locator('#password').fill(user.password)
  await page.getByRole('button', { name: 'Sign In' }).click()
}

/** A short id that makes names and emails new on every run, so a test can run again on the same development stack. */
export const newRun = () => Date.now().toString(36)

export type Person = { firstName: string; lastName: string; email: string; password: string }

export const personOf = (run: string, name: string): Person => ({
  firstName: name,
  lastName: `Run${run}`,
  email: `${name.toLowerCase()}.${run}@example.test`,
  password: `pw-${run}-long-enough`,
})

/** The operator creates a family and a join link for its admin. Returns the link. */
export async function createFamilyWithAdminLink(page: Page, familyName: string): Promise<string> {
  await page.goto('/operator')
  await page.getByLabel('New family name').fill(familyName)
  await page.getByRole('button', { name: 'Create family' }).click()
  await expect(page.getByRole('heading', { name: familyName })).toBeVisible()
  await page.getByRole('button', { name: 'New family admin link' }).click()
  return page.getByRole('textbox', { name: 'Join link', exact: true }).inputValue()
}

/** Someone opens a join link and makes an account. Leaves the page on "Your account is ready". */
export async function joinThroughLink(page: Page, link: string, who: Person, familyName: string) {
  await page.goto(link)
  await expect(page.getByRole('heading', { name: `Join the ${familyName} family` })).toBeVisible()
  await page.getByLabel('First name').fill(who.firstName)
  await page.getByLabel('Last name').fill(who.lastName)
  await page.getByLabel('Email').fill(who.email)
  await page.getByLabel('Password', { exact: true }).fill(who.password)
  await page.getByLabel('Confirm password').fill(who.password)
  await page.getByRole('checkbox').check()
  await page.getByRole('button', { name: 'Create my account' }).click()
  await expect(page.getByText('Your account is ready')).toBeVisible()
}

/** From the "Your account is ready" screen: sign in with the account that was just made. */
export async function signInAfterJoin(page: Page, who: Person) {
  await page.getByRole('button', { name: 'Sign in' }).click()
  await page.locator('#username').fill(who.email)
  await page.locator('#password').fill(who.password)
  await page.getByRole('button', { name: 'Sign In' }).click()
}

/** A state-changing call to the API from a signed-in page, with the CSRF token the browser holds. */
export async function postFromPage(page: Page, path: string, data?: object) {
  const cookies = await page.context().cookies()
  const token = decodeURIComponent(cookies.find((cookie) => cookie.name === 'XSRF-TOKEN')?.value ?? '')
  const response = await page.request.post(path, { data, headers: { 'X-XSRF-TOKEN': token } })
  expect(response.ok(), `${path} answered ${response.status()}`).toBe(true)
  return response
}
