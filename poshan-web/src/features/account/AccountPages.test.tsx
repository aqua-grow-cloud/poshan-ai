import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { describe, expect, it } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'

describe('account area', () => {
  it('shows name, email as the login, consents and family on the profile tab', async () => {
    signedInAs({ ...alice, noAllergyDeclaredAt: '2026-11-14T10:00:00Z' } as typeof alice)
    server.use(http.get('*/api/v1/family', () => HttpResponse.json({ id: 'f1', name: 'Sharma', role: 'FAMILY_ADMIN' })))
    renderAt('/account')

    expect(await screen.findByRole('heading', { name: 'Account' })).toBeInTheDocument()
    expect(screen.getByLabelText('First name')).toHaveValue('Alice')
    expect(screen.getByLabelText('Last name')).toHaveValue('Example')
    expect(within(screen.getByRole('form', { name: 'Your details' })).getByText(alice.email)).toBeInTheDocument()
    expect(screen.getByText(/can't be changed during the pilot/)).toBeInTheDocument()
    expect(await screen.findByText('Accepted 14 Nov 2026')).toBeInTheDocument()
    expect(await screen.findByText('Sharma')).toBeInTheDocument()
    expect(screen.getByText('Family admin')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Profile' })).toHaveAttribute('aria-current', 'page')
  })

  it('saves a new name and shows it in the page header', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/family', () => problem(404, 'You are not part of a family.')))
    let sent: unknown
    renderAt('/account')
    server.use(
      http.patch('*/api/v1/me', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({ ...alice, displayName: 'Priya Rao' })
      }),
    )

    const first = await screen.findByLabelText('First name')
    await userEvent.clear(first)
    await userEvent.type(first, 'Priya')
    const last = screen.getByLabelText('Last name')
    await userEvent.clear(last)
    await userEvent.type(last, 'Rao')
    await userEvent.click(screen.getByRole('button', { name: 'Save changes' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Name saved.')
    expect(sent).toEqual({ firstName: 'Priya', lastName: 'Rao' })
    expect(screen.getAllByText('Priya Rao').length).toBeGreaterThan(0)
  })

  it("shows the API's refusal when the name is not accepted", async () => {
    signedInAs(alice)
    server.use(
      http.get('*/api/v1/family', () => problem(404, 'You are not part of a family.')),
      http.patch('*/api/v1/me', () => problem(400, 'The sign-in system is not available. Try again later.')),
    )
    renderAt('/account')

    await userEvent.click(await screen.findByRole('button', { name: 'Save changes' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Try again later')
  })

  it('moves between the tabs', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/family', () => problem(404, 'You are not part of a family.')))
    renderAt('/account')

    await userEvent.click(await screen.findByRole('link', { name: 'Family' }))
    expect(await screen.findByText('You are not in a family yet')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Family' })).toHaveAttribute('aria-current', 'page')
  })

  it.each([
    ['/family', 'You are not in a family yet'],
  ])('redirects the old %s route', async (path, text) => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/family', () => problem(404, 'You are not part of a family.')))
    renderAt(path)

    expect(await screen.findByText(text)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Family' })).toHaveAttribute('aria-current', 'page')
  })

  it('redirects the old /profile route to food preferences', async () => {
    signedInAs(alice)
    server.use(
      http.get('*/api/v1/cuisines', () => HttpResponse.json([])),
      http.get('*/api/v1/me/profile', () =>
        HttpResponse.json({ diet: 'ANY', maxCookingMinutes: null, cuisines: [], excludedIngredients: [] }),
      ),
    )
    renderAt('/profile')

    expect(await screen.findByRole('heading', { name: 'Food preferences' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Food preferences' })).toHaveAttribute('aria-current', 'page')
  })
})
