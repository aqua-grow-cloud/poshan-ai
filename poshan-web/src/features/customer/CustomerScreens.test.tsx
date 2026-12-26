import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { answers, customerHas } from '@/test/customer'
import { alice, commercialService, problem, renderAt, signedInAs, signedOut } from '@/test/render'
import { server } from '@/test/server'
import { redirectTo } from '@/utils/navigation'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

const menuEntries = () =>
  within(screen.getByRole('navigation', { name: 'Main' }))
    .getAllByRole('link')
    .map((link) => link.textContent)

describe('where the commercial service is switched on', () => {
  beforeEach(() => {
    commercialService(true)
    answers('/menu/plans', [])
    customerHas()
    answers('/me/subscriptions', [])
  })

  it('shows a visitor the public home page with who can order, and lets them sign in', async () => {
    signedOut()
    renderAt('/')

    expect(await screen.findByRole('heading', { level: 1, name: /cooked and delivered/ })).toBeInTheDocument()
    expect(screen.getByText(/food allergy cannot order/)).toBeInTheDocument()
    expect(screen.queryByText(/invitation/i)).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(redirectTo).toHaveBeenCalledWith('/oauth2/authorization/keycloak')
  })

  it('offers a visitor only what works without an account', async () => {
    signedOut()
    renderAt('/discover')

    expect(await screen.findByRole('heading', { name: 'Discover' })).toBeInTheDocument()
    expect(menuEntries()).toEqual(['Discover', 'Create account'])
  })

  it('takes a customer from the start page to their week, with the whole menu', async () => {
    signedInAs(alice)
    renderAt('/')

    expect(await screen.findByRole('heading', { name: 'My week' })).toBeInTheDocument()
    expect(menuEntries()).toEqual(['My week', 'Discover', 'Subscription', 'Account'])
    expect(screen.getByRole('link', { name: 'My week' })).toHaveAttribute('aria-current', 'page')

    await userEvent.click(screen.getByRole('link', { name: 'Subscription' }))
    expect(await screen.findByRole('heading', { name: 'Subscription' })).toBeInTheDocument()
  })

  it('keeps the operator on the dashboard with the staff pages', async () => {
    signedInAs({ ...alice, roles: ['PLATFORM_OPERATOR'] })
    renderAt('/')

    expect(await screen.findByText(/as platform operator/)).toBeInTheDocument()
  })

  it.each(['/week', '/subscription', '/account'])('asks a visitor to sign in at %s', async (path) => {
    signedOut()
    renderAt(path)

    expect(await screen.findByRole('heading', { name: 'Please sign in' })).toBeInTheDocument()
    expect(screen.queryByText(/invitation/i)).not.toBeInTheDocument()
  })

  it.each([
    [true, 'Confirmed'],
    [false, 'Not confirmed yet'],
  ])('shows in the account whether the email is confirmed (%s)', async (emailVerified, text) => {
    signedInAs({ ...alice, emailVerified })
    renderAt('/account')

    expect(await screen.findByRole('heading', { name: 'Account' })).toBeInTheDocument()
    expect(within(screen.getByRole('main')).getByText('alice@poshan.test')).toBeInTheDocument()
    expect(screen.getByText(text)).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Family' })).not.toBeInTheDocument()
  })
})

describe('where the commercial service is switched off', () => {
  beforeEach(() => signedInAs(alice))

  it.each(['/discover', '/week', '/subscription'])('has no page at %s', async (path) => {
    renderAt(path)

    expect(await screen.findByText('Page not found')).toBeInTheDocument()
  })

  it('keeps the family account pages', async () => {
    renderAt('/account')

    expect(await screen.findByRole('link', { name: 'Family' })).toBeInTheDocument()
  })

  it('treats a server that does not say so as switched off', async () => {
    server.use(http.get('*/api/v1/version', () => HttpResponse.json({ version: '0.25.0', commit: 'abc' })))
    renderAt('/discover')

    expect(await screen.findByText('Page not found')).toBeInTheDocument()
  })
})

it('says so when it cannot find out which service this is, and recovers', async () => {
  signedOut()
  server.use(http.get('*/api/v1/version', () => problem(500, 'Broken')))
  renderAt('/')

  expect(await screen.findByRole('alert', {}, { timeout: 4000 })).toHaveTextContent('We could not reach Poshan AI')
  commercialService(true)
  await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

  expect(await screen.findByRole('heading', { level: 1, name: /cooked and delivered/ })).toBeInTheDocument()
})
