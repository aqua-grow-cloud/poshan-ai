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
