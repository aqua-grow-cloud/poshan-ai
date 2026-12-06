import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'

const card = (over: object = {}) => ({
  id: 'r1',
  name: 'Jeera rice',
  kind: 'MEAL',
  cuisine: 'North Indian',
  difficulty: 'EASY',
  totalMinutes: 25,
  servings: 2,
  dietTags: ['VEGETARIAN'],
  kcalPerServing: 347.5,
  approximate: false,
  ...over,
})

beforeEach(() => server.use(http.get('*/api/v1/attribute-classes', () => HttpResponse.json([]))))

describe('recipes page', () => {
  it('lists published recipes with energy per serving, or says it is not available', async () => {
    signedInAs(alice)
    server.use(
      http.get('*/api/v1/recipes', () =>
        HttpResponse.json([card(), card({ id: 'r2', name: 'Sambar', kcalPerServing: null, approximate: true, dietTags: ['VEGAN', 'VEGETARIAN'] })]),
      ),
    )
    renderAt('/recipes')

    expect(await screen.findByText('Jeera rice')).toBeInTheDocument()
    expect(screen.getByText('347.5 kcal per serving')).toBeInTheDocument()
    // Unknown energy is never shown as zero.
    expect(screen.getByText('Energy not available')).toBeInTheDocument()
    expect(screen.queryByText(/0 kcal/)).not.toBeInTheDocument()
    expect(screen.getByRole('link', { name: /Jeera rice/ })).toHaveAttribute('href', '/recipes/r1')
  })

  it('marks an approximate figure', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/recipes', () => HttpResponse.json([card({ approximate: true })])))
    renderAt('/recipes')

    expect(await screen.findByText('≈ 347.5 kcal per serving')).toBeInTheDocument()
  })

  it('sends the filters to the API and shows what comes back', async () => {
    signedInAs(alice)
    const seen: string[] = []
    server.use(
      http.get('*/api/v1/recipes', ({ request }) => {
        seen.push(new URL(request.url).search)
        return HttpResponse.json([card()])
      }),
    )
    renderAt('/recipes')
    await screen.findByText('Jeera rice')

    await userEvent.type(screen.getByLabelText('Name'), 'rice')
    await userEvent.selectOptions(screen.getByLabelText('Diet'), 'VEGAN')
    await userEvent.type(screen.getByLabelText('Ready within (minutes)'), '30')

    await screen.findByText('Jeera rice')
    const last = new URLSearchParams(seen.at(-1))
    expect(last.get('q')).toBe('rice')
    expect(last.get('diet')).toBe('VEGAN')
    expect(last.get('maxMinutes')).toBe('30')
    expect(seen[0]).toBe('')
  })

  it('filters by a category, including what is under it', async () => {
    signedInAs(alice)
    const seen: (string | null)[] = []
    server.use(
      http.get('*/api/v1/categories', () =>
        HttpResponse.json([
          { id: 'c1', name: 'Breakfast', parentId: null, recipeCount: 1 },
          { id: 'c2', name: 'South Indian', parentId: 'c1', recipeCount: 1 },
        ]),
      ),
      http.get('*/api/v1/recipes', ({ request }) => {
        seen.push(new URL(request.url).searchParams.get('category'))
        return HttpResponse.json([card()])
      }),
    )
    renderAt('/recipes')
    await screen.findByText('Jeera rice')

    await userEvent.selectOptions(await screen.findByLabelText('Category'), 'c1')

    await screen.findByText('Jeera rice')
    expect(seen[0]).toBeNull()
    expect(seen.at(-1)).toBe('c1')
  })

  it('filters by attribute values, sending each chosen value', async () => {
    signedInAs(alice)
    const seen: string[][] = []
    server.use(
      http.get('*/api/v1/attribute-classes', () => HttpResponse.json([{
    id: 'k1',
    name: 'Gut health',
    categoryIds: ['c1'],
    attributes: [
      { id: 'a1', name: 'Fibre', kind: 'SINGLE', options: [{ id: 'o1', label: 'Low' }, { id: 'o2', label: 'High' }] },
      { id: 'a2', name: 'Fermented', kind: 'YES_NO', options: [{ id: 'o3', label: 'Yes' }, { id: 'o4', label: 'No' }] },
    ],
  }])),
      http.get('*/api/v1/recipes', ({ request }) => {
        seen.push(new URL(request.url).searchParams.getAll('attribute'))
        return HttpResponse.json([card()])
      }),
    )
    renderAt('/recipes')
    await screen.findByText('Jeera rice')

    await userEvent.click(await screen.findByRole('checkbox', { name: 'High' }))
    await userEvent.click(screen.getByRole('checkbox', { name: 'Yes' }))

    await waitFor(() => expect(seen.at(-1)).toEqual(['o2', 'o3']))
    expect(seen[0]).toEqual([])
  })

  it('explains an empty list differently with and without filters', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/recipes', () => HttpResponse.json([])))
    renderAt('/recipes')

    expect(await screen.findByText('No recipes are published yet.')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Name'), 'zzz')
    expect(await screen.findByText('Try fewer or different filters.')).toBeInTheDocument()
  })

  it('shows an error when the list cannot be loaded', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/recipes', () => problem(500, 'Something went wrong. Please try again.')))
    renderAt('/recipes')

    // A server error is retried once before it is shown.
    expect(await screen.findByRole('alert', {}, { timeout: 4000 })).toHaveTextContent('We could not load the recipes')
  })

  it('is reachable from the dashboard for everyone', async () => {
    signedInAs(alice)
    server.use(
      http.get('*/api/v1/family', () => problem(404, 'You are not part of a family.')),
      http.get('*/api/v1/recipes', () => HttpResponse.json([card()])),
    )
    renderAt('/')

    await userEvent.click(await screen.findByRole('link', { name: /Recipes/ }))

    expect(await screen.findByRole('heading', { name: 'Recipes' })).toBeInTheDocument()
  })
})
