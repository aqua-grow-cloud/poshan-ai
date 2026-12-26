import { type APIResponse, type Browser, expect, type Page } from '@playwright/test'
import { keycloakLogin, type Person, personOf } from '../tests/helpers'

const MAILPIT = process.env.MAILPIT_URL ?? 'http://localhost:8025'

/** How many pixels the page is wider than the window. */
export const overflow = (page: Page) => page.evaluate(() => document.documentElement.scrollWidth - window.innerWidth)

/** The ids of the confirmation mails this address has got so far. */
export const confirmationMails = (email: string) => mails(email, 'Confirm your email address')

async function mails(email: string, subject: string): Promise<string[]> {
  const query = encodeURIComponent(`to:${email} subject:"${subject}"`)
  const found = (await (await fetch(`${MAILPIT}/api/v1/search?query=${query}`)).json()) as { messages: { ID: string }[] }
  return found.messages.map((mail) => mail.ID)
}

/** Waits for a confirmation mail that was not there before, and returns the token in its link. */
export const newConfirmationToken = (email: string, known: string[] = []) =>
  secretInMail(email, 'Confirm your email address', '/verify-email', known)

/** The secret behind the # of the link in an invitation to work with an organisation. */
export const invitationToken = (email: string) => secretInMail(email, 'Invitation to work with', '/organisation-invitation')

async function secretInMail(email: string, subject: string, path: string, known: string[] = []): Promise<string> {
  let id: string | undefined
  await expect(async () => {
    id = (await mails(email, subject)).find((mail) => !known.includes(mail))
    expect(id, 'the mail has arrived').toBeTruthy()
  }).toPass({ timeout: 15_000 })
  const mail = (await (await fetch(`${MAILPIT}/api/v1/message/${id}`)).json()) as { Text: string }
  return mail.Text.split(`${path}#`)[1]?.split(/\s/)[0] ?? ''
}

let customers = 0
export const newCustomer = (): Person => {
  customers += 1
  return personOf(`${Date.now().toString(36)}${process.env.TEST_WORKER_INDEX ?? ''}${customers}`, 'Carla')
}

/** Fills in the sign-up form, opens the link in the mail and signs in. Ends on the page after signing in. */
export async function signUp(page: Page, who: Person) {
  await page.goto('/sign-up')
  await page.getByLabel('First name').fill(who.firstName)
  await page.getByLabel('Last name').fill(who.lastName)
  await page.getByLabel('Email', { exact: true }).fill(who.email)
  await page.getByLabel('Password', { exact: true }).fill(who.password)
  await page.getByLabel('Confirm password').fill(who.password)
  await page.getByRole('checkbox', { name: /18 or older/ }).check()
  await page.getByRole('checkbox', { name: /accept the terms/ }).check()
  await page.getByRole('button', { name: 'Create my account' }).click()
  await expect(page.getByText('Check your email')).toBeVisible()

  await page.goto(`/verify-email#${await newConfirmationToken(who.email)}`)
  await expect(page.getByText('Your email address is confirmed')).toBeVisible()
  await page.getByRole('main').getByRole('button', { name: 'Sign in' }).click()
  await page.locator('#username').fill(who.email)
  await page.locator('#password').fill(who.password)
  await page.getByRole('button', { name: 'Sign In' }).click()
}

/** Answers everything the kitchen asks before a first order. */
export async function getStarted(page: Page) {
  await page.goto('/start')
  await page.getByRole('button', { name: 'Save food wishes' }).click()
  await page.getByRole('checkbox', { name: /no food allergies/ }).check()
  await page.getByRole('button', { name: 'Confirm: no allergy' }).click()
  await page.getByLabel('Street').fill('Herdweg')
  await page.getByLabel('House number').fill('12')
  await page.getByLabel('Postcode').fill('70173')
  await page.getByLabel('City').fill('Stuttgart')
  await page.getByLabel('Phone').fill('+49 711 1234567')
  await page.getByRole('button', { name: 'Save address' }).click()
  await expect(page.getByRole('heading', { name: 'You are ready' })).toBeVisible()
}

/** Opens the order page of the sample plan, for these days only. */
export async function openOrder(page: Page, days: string[]) {
  await page.goto('/discover')
  await page.getByRole('article', { name: 'Sample week: vegetarian' }).getByRole('link').click()
  await page.getByRole('button', { name: 'Choose this plan' }).click()
  await expect(page.getByRole('heading', { name: 'Your order' })).toBeVisible()
  for (const day of ['Monday', 'Tuesday', 'Wednesday', 'Thursday', 'Friday', 'Saturday', 'Sunday']) {
    await page.getByRole('checkbox', { name: day }).setChecked(days.includes(day))
  }
  await expect(page.getByRole('button', { name: /Order and pay/ })).toBeEnabled()
}

export type Id = { id: string }

/** Calls the API as the person who is signed in on a page. */
export class Caller {
  constructor(
    readonly page: Page,
    readonly email: string,
  ) {}

  async get<T>(path: string): Promise<T> {
    return this.read<T>('GET', path, await this.page.request.get(`/api/v1${path}`))
  }

  async send<T = Id>(method: 'POST' | 'PUT', path: string, data?: object): Promise<T> {
    const options = { method, headers: await this.csrf(), ...(data ? { data } : {}) }
    return this.read<T>(method, path, await this.page.request.fetch(`/api/v1${path}`, options))
  }

  async upload(path: string): Promise<void> {
    const file = { name: 'sample.pdf', mimeType: 'application/pdf', buffer: Buffer.from('%PDF-1.7 sample') }
    const response = await this.page.request.post(`/api/v1${path}`, {
      headers: await this.csrf(),
      multipart: { file },
    })
    await this.read('POST', path, response)
  }

  private async csrf() {
    const cookies = await this.page.context().cookies()
    const token = cookies.find((cookie) => cookie.name === 'XSRF-TOKEN')?.value ?? ''
    return { 'X-XSRF-TOKEN': decodeURIComponent(token) }
  }

  private async read<T>(method: string, path: string, response: APIResponse): Promise<T> {
    const body = await response.text()
    expect(response.ok(), `${method} ${path} answered ${response.status()}: ${body}`).toBe(true)
    return (body ? JSON.parse(body) : null) as T
  }
}

export async function signedIn(browser: Browser, user: { email: string; password: string }): Promise<Caller> {
  const page = await (await browser.newContext()).newPage()
  await page.goto('/')
  await page.getByRole('button', { name: 'Sign in' }).click()
  await expect(page).toHaveURL(keycloakLogin)
  await page.locator('#username').fill(user.email)
  await page.locator('#password').fill(user.password)
  await page.getByRole('button', { name: 'Sign In' }).click()
  await expect(page.getByRole('button', { name: 'Sign out' })).toBeVisible()
  return new Caller(page, user.email)
}

/** Moves the clock of the development server (see DevelopmentClock). Always put it back: null is the real time. */
export const moveClock = (caller: Caller, at: Date | null) =>
  caller.send<{ now: string }>('PUT', '/development/clock', { at: at?.toISOString() ?? null })
