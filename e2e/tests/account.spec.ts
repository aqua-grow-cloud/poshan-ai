import { expect, test } from '@playwright/test'
import { createFamilyWithAdminLink, joinThroughLink, newRun, personOf, signIn, signInAfterJoin } from './helpers'
import { operator } from './users'

// Each run uses fresh names and emails, so the test can run again against the same development stack.
const run = newRun()

test('account area: name, family roles and name, food preferences, and the old routes', async ({ browser }) => {
  test.setTimeout(120_000)

  const family = `Rao ${run}`
  const renamed = `Rao-Nair ${run}`
  const priya = personOf(run, 'Priya')
  const arjun = personOf(run, 'Arjun')

  const operatorPage = await (await browser.newContext()).newPage()
  const priyaPage = await (await browser.newContext()).newPage()
  const arjunPage = await (await browser.newContext()).newPage()

  // Set-up: a family with an admin (Priya) and a member (Arjun), made through join links.
  await signIn(operatorPage, operator)
  const adminLink = await createFamilyWithAdminLink(operatorPage, family)
  await joinThroughLink(priyaPage, adminLink, priya, family)
  await signInAfterJoin(priyaPage, priya)
  await expect(priyaPage.getByRole('heading', { name: `Hello, ${priya.firstName} ${priya.lastName}` })).toBeVisible()

  // Profile: the email is the login and cannot be changed; the name can.
  await priyaPage.goto('/account')
  await expect(priyaPage.getByRole('heading', { name: 'Account' })).toBeVisible()
  await expect(priyaPage.getByRole('form', { name: 'Your details' }).getByText(priya.email)).toBeVisible()
  await expect(priyaPage.getByLabel('Email')).toHaveCount(0)
  await expect(priyaPage.getByText('Accepted', { exact: false })).toBeVisible()
  await priyaPage.getByLabel('First name').fill('Priyanka')
  await priyaPage.getByRole('button', { name: 'Save changes' }).click()
  await expect(priyaPage.getByRole('status')).toHaveText('Name saved.')
  await priyaPage.goto('/')
  await expect(priyaPage.getByRole('heading', { name: `Hello, Priyanka ${priya.lastName}` })).toBeVisible()

  // Family: the admin adds a member, promotes and demotes them, and renames the family.
  await priyaPage.goto('/account')
  await priyaPage.getByRole('link', { name: 'Family' }).click()
  await priyaPage.getByLabel(/Who is this link for/).fill('Arjun')
  await priyaPage.getByRole('button', { name: 'New member link' }).click()
  const memberLink = await priyaPage.getByRole('textbox', { name: 'Join link', exact: true }).inputValue()
  await joinThroughLink(arjunPage, memberLink, arjun, family)
  await signInAfterJoin(arjunPage, arjun)
  await arjunPage.goto('/account/family')
  await expect(arjunPage.getByText('You are a member of this family.')).toBeVisible()
  await expect(arjunPage.getByRole('button', { name: 'Rename family' })).toHaveCount(0)

  await priyaPage.reload()
  const arjunRow = priyaPage.getByRole('listitem').filter({ hasText: `${arjun.firstName} ${arjun.lastName}` })
  await arjunRow.getByRole('button', { name: 'Make admin' }).click()
  await expect(arjunRow.getByRole('button', { name: 'Make member' })).toBeVisible()
  await arjunPage.reload()
  await expect(arjunPage.getByText('You are a family admin.')).toBeVisible()

  await arjunRow.getByRole('button', { name: 'Make member' }).click()
  await expect(arjunRow.getByRole('button', { name: 'Make admin' })).toBeVisible()

  await priyaPage.getByRole('button', { name: 'Rename family' }).click()
  await priyaPage.getByLabel('Family name').fill(renamed)
  await priyaPage.getByRole('button', { name: 'Save name' }).click()
  await expect(priyaPage.getByRole('heading', { name: renamed })).toBeVisible()

  // The only admin cannot be removed. (Removing yourself while another admin exists is covered by FamilyApiIT.)
  priyaPage.once('dialog', (dialog) => void dialog.accept())
  const priyaRow = priyaPage.getByRole('listitem').filter({ hasText: `Priyanka ${priya.lastName}` })
  await priyaRow.getByRole('button', { name: 'Remove' }).click()
  await expect(priyaPage.getByRole('alert')).toContainText('at least one admin')

  // Food preferences: saved, reset to the defaults, saved again.
  await priyaPage.getByRole('link', { name: 'Food preferences' }).click()
  await priyaPage.getByLabel('Diet').selectOption('VEGAN')
  await priyaPage.getByRole('button', { name: 'Save preferences' }).click()
  await expect(priyaPage.getByRole('status')).toHaveText('Saved.')
  await priyaPage.reload()
  await expect(priyaPage.getByLabel('Diet')).toHaveValue('VEGAN')
  await priyaPage.getByRole('button', { name: 'Reset to defaults' }).click()
  await expect(priyaPage.getByLabel('Diet')).toHaveValue('ANY')
  await priyaPage.getByRole('button', { name: 'Save preferences' }).click()
  await expect(priyaPage.getByRole('status')).toHaveText('Saved.')
  await priyaPage.reload()
  await expect(priyaPage.getByLabel('Diet')).toHaveValue('ANY')

  // The routes from before the account area still work.
  await priyaPage.goto('/family')
  await expect(priyaPage).toHaveURL(/\/account\/family$/)
  await priyaPage.goto('/profile')
  await expect(priyaPage).toHaveURL(/\/account\/food$/)
})
