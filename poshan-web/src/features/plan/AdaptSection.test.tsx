import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'
import { addDays } from './dates'

const MONDAY = '2026-11-16'

// A fixed clock, so the page opens on Monday of the week these tests use.
beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-11-16T10:00:00Z'))
})
afterEach(() => {
  vi.useRealTimers()
})
const emptyWeek = {
  weekStart: MONDAY,
  editable: true,
  days: Array.from({ length: 7 }, (_, i) => ({ date: addDays(MONDAY, i), entries: [], nutrition: null })),
}
const jeera = {
  id: 'r1',
  name: 'Jeera rice',
  kind: 'MEAL',
  cuisine: 'North Indian',
  difficulty: 'EASY',
  totalMinutes: 25,
  servings: 2,
  dietTags: ['VEGETARIAN'],
  attributeOptionIds: [],
  kcalPerServing: 343.8,
  approximate: false,
}
const before = { kcal: 343.8, proteinG: 5.6, carbsG: 62.4, fatG: 8, fibreG: null }
const after = { kcal: 300.1, proteinG: 6.1, carbsG: 62.4, fatG: 3.5, fibreG: null }
const preview = (changes: object[]) => ({
  recipeId: 'r1',
  recipeName: 'Jeera rice',
  changes,
  before: { total: before, perServing: before, missing: ['FIBRE'], approximate: false },
  after: { total: after, perServing: after, missing: ['FIBRE'], approximate: false },
  dietTagsAfter: ['VEGAN', 'VEGETARIAN'],
})
const swapGhee = { ingredientId: 'i1', ingredientName: 'Ghee', replacementIngredientId: 'i2', replacementName: 'Rapeseed oil' }

function setUp({ available = true, remaining = 5, adaptable = true } = {}) {
  signedInAs(alice)
  server.use(
    http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(emptyWeek)),
    http.get('*/api/v1/me/meal-plan/candidates', () => HttpResponse.json([])),
    http.get('*/api/v1/me/meal-plan/ai', () => HttpResponse.json({ available, remainingToday: remaining })),
    http.get('*/api/v1/me/adaptations/candidates', () =>
      HttpResponse.json(adaptable ? [{ recipe: jeera, conflictingIngredients: ['Ghee'] }] : []),
    ),
  )
}

async function openPicker() {
  renderAt('/plan')
  await userEvent.click(await screen.findByRole('button', { name: 'Add dinner on Mon 16 Nov' }))
  return screen.findByRole('region', { name: 'Recipes I could adapt' })
}

describe('adapt a recipe', () => {
  it('lists recipes that conflict with the person and what conflicts', async () => {
    setUp()

    const section = await openPicker()

    expect(within(section).getByText('Jeera rice')).toBeInTheDocument()
    expect(within(section).getByText(/contains Ghee/)).toBeInTheDocument()
    expect(within(section).getByText(/nothing about you, and nothing is saved until you say so/)).toBeInTheDocument()
  })

  it('shows nothing when no recipe conflicts', async () => {
    setUp({ adaptable: false })
    renderAt('/plan')
    await userEvent.click(await screen.findByRole('button', { name: 'Add dinner on Mon 16 Nov' }))
    await screen.findByRole('region', { name: 'Pick a recipe' })

    expect(screen.queryByRole('region', { name: 'Recipes I could adapt' })).not.toBeInTheDocument()
  })

  it('shows the proposed changes and the nutrition before and after, and saves nothing yet', async () => {
    setUp()
    let saved = false
    server.use(
      http.post('*/api/v1/me/adaptations/propose', () => HttpResponse.json(preview([swapGhee]))),
      http.post('*/api/v1/me/adaptations', () => {
        saved = true
        return HttpResponse.json({ ...jeera, id: 'a1', name: 'Jeera rice (adapted)', adaptedFrom: 'Jeera rice' }, { status: 201 })
      }),
    )
    const section = await openPicker()

    await userEvent.click(within(section).getByRole('button', { name: 'Adapt Jeera rice for me' }))

    const proposal = await within(section).findByRole('group', { name: 'Proposed changes to Jeera rice' })
    expect(within(proposal).getByText('Use Rapeseed oil instead of Ghee')).toBeInTheDocument()
    expect(within(proposal).getByRole('row', { name: /Energy/ })).toHaveTextContent('343.8 kcal')
    expect(within(proposal).getByRole('row', { name: /Energy/ })).toHaveTextContent('300.1 kcal')
    expect(within(proposal).getByRole('row', { name: /Fibre/ })).toHaveTextContent('not available')
    expect(within(proposal).getByText(/steps keep the original ingredient names/)).toBeInTheDocument()
    expect(saved).toBe(false)
  })

  it('says "leave out" when nothing replaces the ingredient', async () => {
    setUp()
    server.use(
      http.post('*/api/v1/me/adaptations/propose', () =>
        HttpResponse.json(preview([{ ...swapGhee, replacementIngredientId: null, replacementName: null }])),
      ),
    )
    const section = await openPicker()

    await userEvent.click(within(section).getByRole('button', { name: 'Adapt Jeera rice for me' }))

    expect(await within(section).findByText('Leave out Ghee')).toBeInTheDocument()
  })

  it('discarding saves nothing, and saving sends exactly the proposed swaps', async () => {
    setUp()
    let sent: unknown
    server.use(
      http.post('*/api/v1/me/adaptations/propose', () => HttpResponse.json(preview([swapGhee]))),
      http.post('*/api/v1/me/adaptations', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({ ...jeera, id: 'a1', name: 'Jeera rice (adapted)', adaptedFrom: 'Jeera rice' }, { status: 201 })
      }),
    )
    const section = await openPicker()
    await userEvent.click(within(section).getByRole('button', { name: 'Adapt Jeera rice for me' }))
    await userEvent.click(await within(section).findByRole('button', { name: 'Discard' }))
    expect(sent).toBeUndefined()
    expect(within(section).getByRole('button', { name: 'Adapt Jeera rice for me' })).toBeInTheDocument()

    await userEvent.click(within(section).getByRole('button', { name: 'Adapt Jeera rice for me' }))
    await userEvent.click(await within(section).findByRole('button', { name: 'Save this version' }))

    expect(await within(section).findByRole('status')).toHaveTextContent('Saved “Jeera rice (adapted)”')
    expect(sent).toEqual({ recipeId: 'r1', swaps: [{ ingredientId: 'i1', replacementIngredientId: 'i2' }] })
  })

  it('cannot start when the AI is off or the day is used up, and says why', async () => {
    setUp({ available: false, remaining: 0 })
    const off = await openPicker()
    expect(within(off).getByRole('button', { name: 'Adapt Jeera rice for me' })).toBeDisabled()
    expect(within(off).getByText(/AI planning is switched off, so recipes cannot be adapted now/)).toBeInTheDocument()
  })

  it('says when all of the day is used', async () => {
    setUp({ available: true, remaining: 0 })
    const section = await openPicker()

    expect(within(section).getByRole('button', { name: 'Adapt Jeera rice for me' })).toBeDisabled()
    expect(within(section).getByText("You have used all of today's AI plans.")).toBeInTheDocument()
  })

  it("shows the server's reason when the AI could not adapt it, and offers to try again", async () => {
    setUp()
    server.use(
      http.post('*/api/v1/me/adaptations/propose', () =>
        problem(502, "The AI's changes did not pass our checks, so nothing was proposed. Please try again."),
      ),
    )
    const section = await openPicker()

    await userEvent.click(within(section).getByRole('button', { name: 'Adapt Jeera rice for me' }))

    expect(await within(section).findByRole('alert')).toHaveTextContent('nothing was proposed')
    expect(within(section).getByRole('button', { name: 'Adapt Jeera rice for me' })).toBeEnabled()
  })
})
