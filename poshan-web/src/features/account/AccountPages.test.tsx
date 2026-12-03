import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { describe, expect, it } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'

describe('account area', () => {
  it('shows name and email on the profile tab, with email as the login', async () => {
    signedInAs(alice)
    renderAt('/account')

    expect(await screen.findByRole('heading', { name: 'Account' })).toBeInTheDocument()
    expect(screen.getByText(alice.email as string, { selector: 'dd' })).toBeInTheDocument()
    expect(screen.getByText(/can't be changed during the pilot/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Profile' })).toHaveAttribute('aria-current', 'page')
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
