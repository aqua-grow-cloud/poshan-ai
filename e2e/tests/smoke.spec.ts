import { expect, type Page, test } from '@playwright/test'
import { alice, operator } from './users'

const keycloakLogin = /\/realms\/poshan\/protocol\/openid-connect\/auth/

async function signIn(page: Page, user: { email: string; password: string }) {
  await page.goto('/')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page).toHaveURL(keycloakLogin)
  await page.locator('#username').fill(user.email)
  await page.locator('#password').fill(user.password)
  await page.getByRole('button', { name: 'Sign In' }).click()
}

test('a visitor without a session is sent to Keycloak with PKCE', async ({ page }) => {
  await page.goto('/')

  await expect(page.getByRole('heading', { name: 'Welcome to Poshan AI' })).toBeVisible()
  await page.getByRole('button', { name: 'Sign in' }).click()

  await expect(page).toHaveURL(keycloakLogin)
  expect(new URL(page.url()).searchParams.get('code_challenge_method')).toBe('S256')
})

test('a user signs in and sees their own name', async ({ page }) => {
  await signIn(page, alice)

  await expect(page.getByRole('heading', { name: `Hello, ${alice.name}` })).toBeVisible()
  await expect(page.getByText('as platform operator')).toHaveCount(0)
})

test('the session cookie is not readable by page scripts', async ({ page }) => {
  await signIn(page, alice)
  await expect(page.getByRole('heading', { name: `Hello, ${alice.name}` })).toBeVisible()

  const visibleToScripts = await page.evaluate(() => document.cookie)
  expect(visibleToScripts).not.toContain('POSHAN_SESSION')

  const session = (await page.context().cookies()).find((cookie) => cookie.name === 'POSHAN_SESSION')
  expect(session?.httpOnly).toBe(true)
  expect(session?.sameSite).toBe('Lax')
})

test('signing out ends both the app session and the Keycloak session', async ({ page }) => {
  await signIn(page, alice)
  await page.getByRole('button', { name: 'Sign out' }).click()

  await expect(page.getByRole('heading', { name: 'Welcome to Poshan AI' })).toBeVisible()
  expect((await page.request.get('/api/v1/me')).status()).toBe(401)

  // Starting login again must ask for credentials, not silently sign back in.
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page.locator('#username')).toBeVisible()
})

test('the platform operator role reaches the UI', async ({ page }) => {
  await signIn(page, operator)

  await expect(page.getByRole('heading', { name: `Hello, ${operator.name}` })).toBeVisible()
  await expect(page.getByText('as platform operator')).toBeVisible()
})

test('the API rejects unauthenticated calls with problem+json', async ({ request }) => {
  const response = await request.get('/api/v1/me', { maxRedirects: 0 })

  expect(response.status()).toBe(401)
  expect(response.headers()['content-type']).toContain('application/problem+json')
  expect(await response.json()).toMatchObject({ status: 401, title: 'Unauthorized' })
})

test('state-changing requests without a CSRF token are refused', async ({ request }) => {
  const response = await request.post('/logout', { maxRedirects: 0 })

  expect(response.status()).toBe(403)
})
