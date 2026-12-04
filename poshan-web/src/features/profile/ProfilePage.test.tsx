import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { describe, expect, it } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'

const saved = (over: object = {}) => ({
  diet: 'ANY',
  maxCookingMinutes: null,
  cuisines: [],
  excludedIngredients: [],
  ...over,
})

function pickers() {
  server.use(
    http.get('*/api/v1/cuisines', () => HttpResponse.json(['North Indian', 'South Indian'])),
    http.get('*/api/v1/ingredients', ({ request }) => {
      const q = new URL(request.url).searchParams.get('q')
      return HttpResponse.json(q === 'gh' ? [{ id: 'i1', name: 'Ghee' }] : [])
    }),
  )
}

describe('food preferences page', () => {
  it('shows what is saved and says nobody else can see it', async () => {
    signedInAs(alice)
    pickers()
    server.use(
      http.get('*/api/v1/me/profile', () =>
        HttpResponse.json(saved({ diet: 'VEGAN', maxCookingMinutes: 30, cuisines: ['North Indian'], excludedIngredients: [{ id: 'i1', name: 'Ghee' }] })),
      ),
    )
    renderAt('/account/food')

    expect(await screen.findByLabelText('Diet')).toHaveValue('VEGAN')
    expect(screen.getByLabelText(/Longest I want to spend cooking/)).toHaveValue('30')
    expect(await screen.findByRole('checkbox', { name: 'North Indian' })).toBeChecked()
    expect(screen.getByRole('checkbox', { name: 'South Indian' })).not.toBeChecked()
    expect(screen.getByText('Ghee')).toBeInTheDocument()
    expect(screen.getByText(/Only you can see this/)).toBeInTheDocument()
    expect(screen.queryByText(/weight|height|age/i)).not.toBeInTheDocument()
  })

  it('searches ingredients, adds one to avoid, and saves everything in one request', async () => {
    signedInAs(alice)
    pickers()
    let sent: unknown
    server.use(
      http.get('*/api/v1/me/profile', () => HttpResponse.json(saved())),
      http.put('*/api/v1/me/profile', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json(saved({ diet: 'VEGETARIAN', maxCookingMinutes: 45, cuisines: ['South Indian'], excludedIngredients: [{ id: 'i1', name: 'Ghee' }] }))
      }),
    )
    renderAt('/account/food')

    await userEvent.selectOptions(await screen.findByLabelText('Diet'), 'VEGETARIAN')
    await userEvent.type(screen.getByLabelText(/Longest I want to spend cooking/), '45')
    await userEvent.click(await screen.findByRole('checkbox', { name: 'South Indian' }))
    await userEvent.type(screen.getByLabelText('Search ingredients to avoid'), 'gh')
    await userEvent.click(await screen.findByRole('button', { name: 'Avoid Ghee' }))
    expect(within(screen.getByRole('region', { name: 'Ingredients I avoid' })).getByText('Ghee')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Save preferences' }))

    expect(await screen.findByRole('status')).toHaveTextContent('Saved.')
    expect(sent).toEqual({ diet: 'VEGETARIAN', maxCookingMinutes: 45, cuisines: ['South Indian'], excludedIngredientIds: ['i1'] })
  })

  it('resets the form to the defaults and saves nothing until asked', async () => {
    signedInAs(alice)
    pickers()
    let sent: unknown
    let puts = 0
    server.use(
      http.get('*/api/v1/me/profile', () =>
        HttpResponse.json(
          saved({ diet: 'VEGAN', maxCookingMinutes: 30, cuisines: ['North Indian'], excludedIngredients: [{ id: 'i1', name: 'Ghee' }] }),
        ),
      ),
      http.put('*/api/v1/me/profile', async ({ request }) => {
        puts += 1
        sent = await request.json()
        return HttpResponse.json(saved())
      }),
    )
    renderAt('/account/food')

    await userEvent.click(await screen.findByRole('button', { name: 'Reset to defaults' }))

    expect(screen.getByLabelText('Diet')).toHaveValue('ANY')
    expect(screen.getByLabelText(/Longest I want to spend cooking/)).toHaveValue('')
    expect(await screen.findByRole('checkbox', { name: 'North Indian' })).not.toBeChecked()
    expect(screen.getByText('Nothing excluded.')).toBeInTheDocument()
    expect(puts).toBe(0)

    await userEvent.click(screen.getByRole('button', { name: 'Save preferences' }))
    expect(await screen.findByRole('status')).toHaveTextContent('Saved.')
    expect(sent).toEqual({ diet: 'ANY', maxCookingMinutes: null, cuisines: [], excludedIngredientIds: [] })
  })

  it('removes an excluded ingredient', async () => {
    signedInAs(alice)
    pickers()
    let sent: { excludedIngredientIds?: string[] } = {}
    server.use(
      http.get('*/api/v1/me/profile', () => HttpResponse.json(saved({ excludedIngredients: [{ id: 'i1', name: 'Ghee' }] }))),
      http.put('*/api/v1/me/profile', async ({ request }) => {
        sent = (await request.json()) as typeof sent
        return HttpResponse.json(saved())
      }),
    )
    renderAt('/account/food')

    await userEvent.click(await screen.findByRole('button', { name: 'Remove Ghee' }))
    expect(screen.getByText('Nothing excluded.')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Save preferences' }))

    await screen.findByRole('status')
    expect(sent.excludedIngredientIds).toEqual([])
  })

  it('does not send an invalid cooking time', async () => {
    signedInAs(alice)
    pickers()
    let called = false
    server.use(
      http.get('*/api/v1/me/profile', () => HttpResponse.json(saved())),
      http.put('*/api/v1/me/profile', () => {
        called = true
        return HttpResponse.json(saved())
      }),
    )
    renderAt('/account/food')

    await userEvent.type(await screen.findByLabelText(/Longest I want to spend cooking/), '2')

    expect(screen.getByText('Enter a number from 5 to 480, or leave it empty.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Save preferences' })).toBeDisabled()
    expect(called).toBe(false)
  })

  it("shows the server's reason when saving is refused", async () => {
    signedInAs(alice)
    pickers()
    server.use(
      http.get('*/api/v1/me/profile', () => HttpResponse.json(saved())),
      http.put('*/api/v1/me/profile', () => problem(400, 'One of the ingredients is not available. Remove it and try again.')),
    )
    renderAt('/account/food')

    await userEvent.click(await screen.findByRole('button', { name: 'Save preferences' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Remove it and try again')
  })

  it('says no ingredient matches, and is reachable from the dashboard', async () => {
    signedInAs(alice)
    pickers()
    server.use(
      http.get('*/api/v1/family', () => problem(404, 'You are not part of a family.')),
      http.get('*/api/v1/me/profile', () => HttpResponse.json(saved())),
    )
    renderAt('/')

    await userEvent.click(await screen.findByRole('link', { name: /Food preferences/ }))
    await userEvent.type(await screen.findByLabelText('Search ingredients to avoid'), 'zz')

    expect(await screen.findByText('No ingredient matches.')).toBeInTheDocument()
  })
})
