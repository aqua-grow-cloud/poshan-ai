import { expect, type Page, test } from '@playwright/test'
import { signIn } from './helpers'
import { operator } from './users'

// Each run uses fresh names and emails, so the test can run again against the same development stack.
const run = Date.now().toString(36)
const person = (name: string) => ({
  firstName: name,
  lastName: `Run${run}`,
  email: `${name.toLowerCase()}.${run}@example.test`,
  password: `pw-${run}-long-enough`,
})

async function createFamilyWithAdminLink(page: Page, familyName: string): Promise<string> {
  await page.goto('/operator')
  await page.getByLabel('New family name').fill(familyName)
  await page.getByRole('button', { name: 'Create family' }).click()
  await expect(page.getByRole('heading', { name: familyName })).toBeVisible()
  await page.getByRole('button', { name: 'New family admin link' }).click()
  return page.getByRole('textbox', { name: 'Join link', exact: true }).inputValue()
}

async function joinThroughLink(page: Page, link: string, who: ReturnType<typeof person>, familyName: string) {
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

test('operator, family admins and members: onboarding through join links, and families stay apart', async ({
  browser,
}) => {
  const sharma = `Sharma ${run}`
  const iyer = `Iyer ${run}`
  const priya = person('Priya')
  const arjun = person('Arjun')
  const meera = person('Meera')

  const operatorPage = await (await browser.newContext()).newPage()
  const priyaPage = await (await browser.newContext()).newPage()
  const arjunPage = await (await browser.newContext()).newPage()
  const meeraPage = await (await browser.newContext()).newPage()

  // 1. The operator creates a family and a join link for its admin.
  await signIn(operatorPage, operator)
  await expect(operatorPage.getByText('as platform operator')).toBeVisible()
  const adminLink = await createFamilyWithAdminLink(operatorPage, sharma)

  // 2. The admin follows the link, makes an account, signs in, and makes a link for a member.
  await joinThroughLink(priyaPage, adminLink, priya, sharma)
  await expect(priyaPage.getByRole('textbox', { name: 'Join link', exact: true })).toHaveCount(0)
  await priyaPage.getByRole('button', { name: 'Sign in' }).click()
  await priyaPage.locator('#username').fill(priya.email)
  await priyaPage.locator('#password').fill(priya.password)
  await priyaPage.getByRole('button', { name: 'Sign In' }).click()
  await expect(priyaPage.getByRole('heading', { name: `Hello, ${priya.firstName} ${priya.lastName}` })).toBeVisible()
  await priyaPage.getByRole('link', { name: new RegExp(sharma) }).click()
  await expect(priyaPage.getByText('You are a family admin.')).toBeVisible()
  await priyaPage.getByLabel(/Who is this link for/).fill('Arjun')
  await priyaPage.getByRole('button', { name: 'New member link' }).click()
  const memberLink = await priyaPage.getByRole('textbox', { name: 'Join link', exact: true }).inputValue()

  // 3. The member joins, and the same link cannot be used twice.
  await joinThroughLink(arjunPage, memberLink, arjun, sharma)
  await arjunPage.getByRole('button', { name: 'Sign in' }).click()
  await arjunPage.locator('#username').fill(arjun.email)
  await arjunPage.locator('#password').fill(arjun.password)
  await arjunPage.getByRole('button', { name: 'Sign In' }).click()
  await arjunPage.getByRole('link', { name: new RegExp(sharma) }).click()
  await expect(arjunPage.getByText('You are a member of this family.')).toBeVisible()
  await expect(arjunPage.getByRole('button', { name: /link/i })).toHaveCount(0)
  await meeraPage.goto(memberLink)
  await expect(meeraPage.getByText('This link has already been used')).toBeVisible()

  await priyaPage.reload()
  await expect(priyaPage.getByText(`${arjun.firstName} ${arjun.lastName}`)).toBeVisible()

  // 4. A second family: its admin sees only their own family, and nobody can reach across.
  const secondAdminLink = await createFamilyWithAdminLink(operatorPage, iyer)
  const secondFamilyUrl = operatorPage.url()
  await joinThroughLink(meeraPage, secondAdminLink, meera, iyer)
  await meeraPage.getByRole('button', { name: 'Sign in' }).click()
  await meeraPage.locator('#username').fill(meera.email)
  await meeraPage.locator('#password').fill(meera.password)
  await meeraPage.getByRole('button', { name: 'Sign In' }).click()
  await meeraPage.getByRole('link', { name: new RegExp(iyer) }).click()
  await expect(meeraPage.getByRole('heading', { name: iyer })).toBeVisible()
  await expect(meeraPage.getByText(priya.firstName)).toHaveCount(0)
  await expect(meeraPage.getByText(arjun.firstName)).toHaveCount(0)

  // Family admins are not operators, and the first family's admin cannot see the second family.
  const secondFamilyId = secondFamilyUrl.split('/').pop()
  const operatorEndpoint = await priyaPage.request.get(`/api/v1/operator/families/${secondFamilyId}`)
  expect(operatorEndpoint.status()).toBe(403)
  const ownMembers = await priyaPage.request.get('/api/v1/family/members')
  expect(await ownMembers.text()).not.toContain(meera.firstName)
})
