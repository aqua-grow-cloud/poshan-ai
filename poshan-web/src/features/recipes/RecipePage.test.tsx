import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'

const nutrients = (over: object = {}) => ({ kcal: 347.5, proteinG: 5.6, carbsG: 40, fatG: 8, fibreG: null, ...over })
const recipe = (over: object = {}) => ({
  id: 'r1',
  name: 'Jeera rice',
  description: 'Rice with ghee.',
  cuisine: 'North Indian',
  prepMinutes: 5,
  cookMinutes: 20,
  difficulty: 'EASY',
  servings: 2,
  dietTags: ['VEGETARIAN'],
  attributeOptionIds: [],
  ingredients: [
    { ingredientName: 'Basmati rice', quantityG: 160, quantityEstimated: false, note: null },
    { ingredientName: 'Curry leaves', quantityG: 5, quantityEstimated: true, note: 'a few leaves' },
  ],
  steps: ['Rinse the rice.', 'Cook with ghee and salt.'],
  allergens: ['MILK'],
  nutrition: {
    total: nutrients({ kcal: 695, proteinG: 11.2 }),
    perServing: nutrients(),
    missing: ['FIBRE'],
    approximate: false,
  },
  ...over,
})

beforeEach(() => server.use(http.get('*/api/v1/attribute-classes', () => HttpResponse.json([]))))

describe('recipe page', () => {
  it('shows the attribute values the recipe carries, grouped by class', async () => {
    signedInAs(alice)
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
      http.get('*/api/v1/recipes/r1', () => HttpResponse.json(recipe({ attributeOptionIds: ['o2', 'o3'] }))),
    )
    renderAt('/recipes/r1')

    const group = await screen.findByLabelText('Gut health')
    expect(group).toHaveTextContent(/Fibre:\s*High/)
    expect(group).toHaveTextContent(/Fermented:\s*Yes/)
  })

  it('shows ingredients, method and per-serving nutrition', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/recipes/r1', () => HttpResponse.json(recipe())))
    renderAt('/recipes/r1')

    expect(await screen.findByRole('heading', { name: 'Jeera rice' })).toBeInTheDocument()
    expect(screen.getByText('Basmati rice')).toBeInTheDocument()
    expect(screen.getByText('160 g')).toBeInTheDocument()
    expect(screen.getByText('Rinse the rice.')).toBeInTheDocument()
    const nutrition = screen.getByRole('region', { name: 'Nutrition' })
    const energy = within(nutrition).getByRole('row', { name: /Energy/ })
    expect(energy).toHaveTextContent('347.5 kcal')
    expect(energy).toHaveTextContent('695 kcal')
  })

  it('says "not available" for a missing value and never shows it as zero', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/recipes/r1', () => HttpResponse.json(recipe())))
    renderAt('/recipes/r1')

    const fibre = within(await screen.findByRole('region', { name: 'Nutrition' })).getByRole('row', { name: /Fibre/ })
    expect(fibre).toHaveTextContent('Not available')
    expect(fibre).not.toHaveTextContent('0 g')
    expect(screen.getByText(/no total is shown rather than a wrong one/)).toBeInTheDocument()
    expect(screen.getByText(/Calories are calculated from protein, carbohydrate and fat/)).toBeInTheDocument()
  })

  it('marks estimated amounts and approximate figures', async () => {
    signedInAs(alice)
    server.use(
      http.get('*/api/v1/recipes/r1', () =>
        HttpResponse.json(
          recipe({ nutrition: { total: nutrients(), perServing: nutrients(), missing: [], approximate: true } }),
        ),
      ),
    )
    renderAt('/recipes/r1')

    expect(await screen.findByText(/about\s*5 g/)).toBeInTheDocument()
    const energy = within(screen.getByRole('region', { name: 'Nutrition' })).getByRole('row', { name: /Energy/ })
    expect(energy).toHaveTextContent('≈ 347.5 kcal')
    expect(screen.getByText(/at least one amount in this recipe is an estimate/)).toBeInTheDocument()
  })

  it('states allergens as information only', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/recipes/r1', () => HttpResponse.json(recipe())))
    renderAt('/recipes/r1')

    expect(await screen.findByText(/Contains: milk/)).toHaveTextContent('no promise about allergy safety')
  })

  it('does not claim a recipe is allergen-free when none are recorded', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/recipes/r1', () => HttpResponse.json(recipe({ allergens: [] }))))
    renderAt('/recipes/r1')

    expect(await screen.findByText(/not an allergy-safety promise/)).toBeInTheDocument()
  })

  it('says a recipe is not available when the API answers 404', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/recipes/r1', () => problem(404, 'This recipe does not exist.')))
    renderAt('/recipes/r1')

    expect(await screen.findByText('This recipe is not available')).toBeInTheDocument()
  })

  it('labels a recipe adapted for the person and says its steps keep the original names', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/recipes/r1', () => HttpResponse.json(recipe({ adaptedFrom: 'Jeera rice' }))))
    renderAt('/recipes/r1')

    expect(await screen.findByText('Adapted for you from Jeera rice. Only you can see it.')).toBeInTheDocument()
    expect(screen.getByText(/still use the names of the original ingredients/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Delete my adapted version' })).toBeInTheDocument()
  })

  it('offers no deleting for a catalogue recipe', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/recipes/r1', () => HttpResponse.json(recipe())))
    renderAt('/recipes/r1')

    await screen.findByRole('heading', { name: 'Jeera rice' })

    expect(screen.queryByText(/Adapted for you/)).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Delete my adapted version' })).not.toBeInTheDocument()
  })

  it('deletes only after the person confirms, then goes back to the recipes', async () => {
    signedInAs(alice)
    let deleted = 0
    server.use(
      http.get('*/api/v1/recipes/r1', () => HttpResponse.json(recipe({ adaptedFrom: 'Jeera rice' }))),
      http.get('*/api/v1/recipes', () => HttpResponse.json([])),
      http.delete('*/api/v1/me/adaptations/r1', () => {
        deleted += 1
        return new HttpResponse(null, { status: 204 })
      }),
    )
    const confirm = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true)
    renderAt('/recipes/r1')

    await userEvent.click(await screen.findByRole('button', { name: 'Delete my adapted version' }))
    expect(deleted).toBe(0)
    await userEvent.click(screen.getByRole('button', { name: 'Delete my adapted version' }))

    expect(await screen.findByRole('heading', { name: 'Recipes' })).toBeInTheDocument()
    expect(deleted).toBe(1)
    expect(confirm).toHaveBeenCalledTimes(2)
  })
})
