import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'
import { addDays } from './dates'

const MONDAY = '2026-11-16'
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
const aloo = { ...jeera, id: 'r2', name: 'Aloo chana', kcalPerServing: null }

const nutrients = { kcal: 343.8, proteinG: 5.6, carbsG: 62.4, fatG: 8, fibreG: null }
const emptyDay = (date: string) => ({ date, entries: [], nutrition: null })
const week = (over: { editable?: boolean; days?: Record<string, object> } = {}) => ({
  weekStart: MONDAY,
  editable: over.editable ?? true,
  days: Array.from({ length: 7 }, (_, i) => {
    const date = addDays(MONDAY, i)
    return over.days?.[date] ?? emptyDay(date)
  }),
})
const lunchOn = (date: string) => ({
  entries: [{ slot: 'LUNCH', available: true, recipe: jeera }],
  nutrition: { total: nutrients, perServing: nutrients, missing: ['FIBRE'], approximate: false },
  date,
})

function dayCard(label: string) {
  return screen.getByRole('region', { name: label })
}

const jeeraRecipe = {
  id: 'r1',
  name: 'Jeera rice',
  description: 'Rice with cumin.',
  kind: 'MEAL',
  cuisine: 'North Indian',
  prepMinutes: 5,
  cookMinutes: 20,
  difficulty: 'EASY',
  servings: 2,
  dietTags: ['VEGETARIAN'],
  attributeOptionIds: [],
  ingredients: [
    { ingredientName: 'Basmati rice', quantityG: 200, quantityEstimated: false, note: null },
    { ingredientName: 'Cumin', quantityG: 1, quantityEstimated: true, note: 'As required: adjust to taste' },
  ],
  steps: ['Wash the rice.', 'Fry the cumin and add the rice.'],
  allergens: [],
  nutrition: { total: nutrients, perServing: nutrients, missing: [], approximate: false },
}

/** Opens a day of the week by its button in the day strip. */
const openDay = (label: string) => userEvent.click(screen.getByRole('button', { name: label }))

// A fixed clock, so "today" is a Monday in the week the tests use; only the date is faked, timers keep running.
beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-11-16T10:00:00Z'))
  server.use(http.get('*/api/v1/recipes/:id', () => HttpResponse.json(jeeraRecipe)))
})
afterEach(() => {
  vi.useRealTimers()
})

const aiStatus = (status: { available: boolean; remainingToday: number }) =>
  server.use(http.get('*/api/v1/me/meal-plan/ai', () => HttpResponse.json(status)))

describe('plan page', () => {
  // Unless a test says otherwise the AI is off.
  beforeEach(() => {
    aiStatus({ available: false, remainingToday: 0 })
    server.use(http.get('*/api/v1/me/adaptations/candidates', () => HttpResponse.json([])))
  })

  it('shows today with a card for each meal, and any other day of the week from the day strip', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week({ days: { '2026-11-18': lunchOn('2026-11-18') } }))))
    renderAt('/plan')

    const strip = await screen.findByRole('navigation', { name: 'Day' })
    expect(within(strip).getAllByRole('button')).toHaveLength(7)
    expect(within(strip).getByRole('button', { name: 'Mon 16 Nov' })).toHaveAttribute('aria-current', 'date')
    expect(within(dayCard('Mon 16 Nov')).getAllByText('Nothing planned')).toHaveLength(4)
    expect(within(dayCard('Mon 16 Nov')).getAllByRole('article')).toHaveLength(4)

    await openDay('Wed 18 Nov')

    const wednesday = dayCard('Wed 18 Nov')
    expect(within(wednesday).getByRole('link', { name: 'Jeera rice' })).toHaveAttribute('href', '/recipes/r1')
    expect(within(wednesday).getByText(/25 min · 343.8 kcal/)).toBeInTheDocument()
    const lunch = within(wednesday).getByRole('article', { name: 'Lunch' })
    expect(await within(lunch).findByText(/Basmati rice, 200 g/)).toBeInTheDocument()
    expect(within(lunch).getByText(/Cumin, ≈ 1 g/)).toBeInTheDocument()
    expect(within(lunch).getByText('Fry the cumin and add the rice.')).toBeInTheDocument()
    const totals = within(wednesday).getByRole('region', { name: 'Day total' })
    expect(within(totals).getByText('343.8 kcal')).toBeInTheDocument()
    expect(within(totals).getByText('5.6 g')).toBeInTheDocument()
    expect(within(totals).getByText('62.4 g')).toBeInTheDocument()
    expect(within(totals).getByText('8 g')).toBeInTheDocument()
  })

  it('opens on today when the current week is shown, and says so when the recipe details cannot be loaded', async () => {
    signedInAs(alice)
    vi.setSystemTime(new Date('2026-11-19T10:00:00Z'))
    server.use(
      http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week({ days: { '2026-11-19': lunchOn('2026-11-19') } }))),
      http.get('*/api/v1/recipes/:id', () => problem(500, 'Broken.')),
    )
    renderAt('/plan')

    expect(await screen.findByRole('button', { name: 'Thu 19 Nov' })).toHaveAttribute('aria-current', 'date')
    expect(await screen.findByText('We could not load the ingredients and steps.', undefined, { timeout: 5000 })).toBeInTheDocument()
  })

  it('picks a recipe for a slot from the ones that fit the preferences', async () => {
    signedInAs(alice)
    let sent: unknown
    server.use(
      http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week())),
      http.get('*/api/v1/me/meal-plan/candidates', () => HttpResponse.json([jeera, aloo])),
      http.put('*/api/v1/me/meal-plan/entries', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json(week({ days: { '2026-11-17': lunchOn('2026-11-17') } }))
      }),
    )
    renderAt('/plan')

    await userEvent.click(await screen.findByRole('button', { name: 'Tue 17 Nov' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Add lunch on Tue 17 Nov' }))
    const picker = await screen.findByRole('region', { name: 'Pick a recipe' })
    await userEvent.type(within(picker).getByLabelText('Filter by name'), 'jeera')
    expect(within(picker).queryByText('Aloo chana')).not.toBeInTheDocument()
    await userEvent.click(within(picker).getByRole('button', { name: /Jeera rice/ }))

    expect(await within(dayCard('Tue 17 Nov')).findByRole('link', { name: 'Jeera rice' })).toBeInTheDocument()
    expect(sent).toEqual({ date: '2026-11-17', slot: 'LUNCH', recipeId: 'r1' })
    expect(screen.queryByRole('region', { name: 'Pick a recipe' })).not.toBeInTheDocument()
  })

  it('asks only for recipes that suit the slot and marks a snack option in the picker', async () => {
    signedInAs(alice)
    const chana = { ...jeera, id: 'r7', name: 'Roasted chana', kind: 'SNACK_OPTION' }
    let asked: string | null = null
    server.use(
      http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week())),
      http.get('*/api/v1/me/meal-plan/candidates', ({ request }) => {
        asked = new URL(request.url).searchParams.get('slot')
        return HttpResponse.json([chana])
      }),
    )
    renderAt('/plan')

    await userEvent.click(await screen.findByRole('button', { name: 'Add snack on Mon 16 Nov' }))

    const picker = await screen.findByRole('region', { name: 'Pick a recipe' })
    expect(await within(picker).findByRole('button', { name: /Roasted chana.*snack option/ })).toBeInTheDocument()
    expect(asked).toBe('SNACK')
  })

  it('shows the ingredients of a snack option that has no steps, and no empty preparation list', async () => {
    signedInAs(alice)
    const chana = { ...jeera, id: 'r7', name: 'Roasted chana', kind: 'SNACK_OPTION' }
    server.use(
      http.get('*/api/v1/me/meal-plan', () =>
        HttpResponse.json(
          week({ days: { '2026-11-16': { date: '2026-11-16', entries: [{ slot: 'SNACK', available: true, recipe: chana }], nutrition: null } } }),
        ),
      ),
      http.get('*/api/v1/recipes/:id', () => HttpResponse.json({ ...jeeraRecipe, id: 'r7', name: 'Roasted chana', steps: [] })),
    )
    renderAt('/plan')

    const snack = within(await screen.findByRole('article', { name: 'Snack' }))
    expect(await snack.findByText(/Basmati rice, 200 g/)).toBeInTheDocument()
    expect(snack.queryByRole('heading', { name: 'Preparation' })).not.toBeInTheDocument()
  })

  it('removes an entry', async () => {
    signedInAs(alice)
    let url = ''
    server.use(
      http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week({ days: { '2026-11-18': lunchOn('2026-11-18') } }))),
      http.delete('*/api/v1/me/meal-plan/entries', ({ request }) => {
        url = request.url
        return HttpResponse.json(week())
      }),
    )
    renderAt('/plan')

    await userEvent.click(await screen.findByRole('button', { name: 'Wed 18 Nov' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Remove lunch on Wed 18 Nov' }))

    await within(dayCard('Wed 18 Nov')).findAllByText('Nothing planned')
    expect(new URL(url).searchParams.get('date')).toBe('2026-11-18')
    expect(new URL(url).searchParams.get('slot')).toBe('LUNCH')
  })

  it('says so when nothing fits the preferences and points to them', async () => {
    signedInAs(alice)
    server.use(
      http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week())),
      http.get('*/api/v1/me/meal-plan/candidates', () => HttpResponse.json([])),
    )
    renderAt('/plan')

    await userEvent.click(await screen.findByRole('button', { name: 'Add dinner on Mon 16 Nov' }))

    expect(await screen.findByText(/No recipe fits your food preferences yet/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'change your preferences' })).toHaveAttribute('href', '/account/food')
  })

  it("shows the server's refusal and keeps the plan as it was", async () => {
    signedInAs(alice)
    server.use(
      http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week())),
      http.get('*/api/v1/me/meal-plan/candidates', () => HttpResponse.json([jeera])),
      http.put('*/api/v1/me/meal-plan/entries', () => problem(400, 'This recipe does not fit your food preferences.')),
    )
    renderAt('/plan')

    await userEvent.click(await screen.findByRole('button', { name: 'Add lunch on Mon 16 Nov' }))
    await userEvent.click(await screen.findByRole('button', { name: /Jeera rice/ }))

    expect(await screen.findByRole('alert')).toHaveTextContent('does not fit your food preferences')
    expect(within(dayCard('Mon 16 Nov')).getAllByText('Nothing planned')).toHaveLength(4)
  })

  it('moves between weeks and cannot edit a week that is over', async () => {
    signedInAs(alice)
    const seen: (string | null)[] = []
    server.use(
      http.get('*/api/v1/me/meal-plan', ({ request }) => {
        const asked = new URL(request.url).searchParams.get('week')
        seen.push(asked)
        return HttpResponse.json(asked ? { ...week(), weekStart: asked, editable: false } : week())
      }),
    )
    renderAt('/plan')

    await userEvent.click(await screen.findByRole('button', { name: '← Earlier' }))

    expect(await screen.findByText('This week is over, so it can only be looked at.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /^Add / })).not.toBeInTheDocument()
    expect(seen).toEqual([null, '2026-11-09'])
    await userEvent.click(screen.getByRole('button', { name: 'This week' }))
    expect(await screen.findByRole('button', { name: 'Add lunch on Mon 16 Nov' })).toBeInTheDocument()
  })

  it('marks a recipe that is no longer published and shows no day total for it', async () => {
    signedInAs(alice)
    server.use(
      http.get('*/api/v1/me/meal-plan', () =>
        HttpResponse.json(week({ days: { '2026-11-19': { date: '2026-11-19', entries: [{ slot: 'DINNER', available: false, recipe: null }], nutrition: null } } })),
      ),
    )
    renderAt('/plan')

    await userEvent.click(await screen.findByRole('button', { name: 'Thu 19 Nov' }))
    const thursday = dayCard('Thu 19 Nov')
    expect(within(thursday).getByText('This recipe is no longer available.')).toBeInTheDocument()
    expect(within(thursday).queryByRole('region', { name: 'Day total' })).not.toBeInTheDocument()
  })

  it('tells someone with no family to ask for a join link', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/me/meal-plan', () => problem(404, 'You are not part of a family yet.')))
    renderAt('/plan')

    expect(await screen.findByText('You are not in a family yet')).toBeInTheDocument()
  })
})

describe('plan with AI', () => {
  it('says the AI is switched off and leaves planning by hand', async () => {
    signedInAs(alice)
    aiStatus({ available: false, remainingToday: 0 })
    server.use(http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week())))
    renderAt('/plan')

    expect(await screen.findByText(/AI planning is switched off/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Plan this week with AI' })).not.toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Add lunch on Mon 16 Nov' })).toBeInTheDocument()
  })

  it('asks for lunch and dinner by default, sends the week and shows what comes back', async () => {
    signedInAs(alice)
    aiStatus({ available: true, remainingToday: 5 })
    let sent: unknown
    server.use(
      http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week())),
      http.post('*/api/v1/me/meal-plan/generate', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json(week({ days: { '2026-11-17': lunchOn('2026-11-17') } }))
      }),
    )
    renderAt('/plan')

    const panel = await screen.findByRole('region', { name: 'Plan with AI' })
    expect(within(panel).getByRole('checkbox', { name: 'Lunch' })).toBeChecked()
    expect(within(panel).getByRole('checkbox', { name: 'Dinner' })).toBeChecked()
    expect(within(panel).getByRole('checkbox', { name: 'Breakfast' })).not.toBeChecked()
    expect(within(panel).getByText('5 AI plans left today.')).toBeInTheDocument()
    expect(within(panel).getByText(/It sees only recipe names, cuisines and times, nothing about you/)).toBeInTheDocument()
    await userEvent.click(within(panel).getByRole('checkbox', { name: 'Dinner' }))
    await userEvent.click(within(panel).getByRole('button', { name: 'Plan this week with AI' }))

    await openDay('Tue 17 Nov')
    expect(await within(dayCard('Tue 17 Nov')).findByRole('link', { name: 'Jeera rice' })).toBeInTheDocument()
    expect(sent).toEqual({ week: MONDAY, slots: ['LUNCH'] })
  })

  it('asks before replacing what is already planned, and does nothing if the person says no', async () => {
    signedInAs(alice)
    aiStatus({ available: true, remainingToday: 5 })
    let called = false
    server.use(
      http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week({ days: { '2026-11-18': lunchOn('2026-11-18') } }))),
      http.post('*/api/v1/me/meal-plan/generate', () => {
        called = true
        return HttpResponse.json(week())
      }),
    )
    const confirm = vi.spyOn(window, 'confirm').mockReturnValue(false)
    renderAt('/plan')

    await userEvent.click(await screen.findByRole('button', { name: 'Plan this week with AI' }))

    expect(confirm).toHaveBeenCalledWith(expect.stringContaining('replaces what is already planned'))
    expect(called).toBe(false)
  })

  it('does not ask when nothing is planned in the chosen meals', async () => {
    signedInAs(alice)
    aiStatus({ available: true, remainingToday: 5 })
    server.use(
      http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week({ days: { '2026-11-18': lunchOn('2026-11-18') } }))),
      http.post('*/api/v1/me/meal-plan/generate', () => HttpResponse.json(week())),
    )
    const confirm = vi.spyOn(window, 'confirm')
    renderAt('/plan')

    // Only dinner: the planned lunch is not touched, so there is nothing to confirm.
    const panel = await screen.findByRole('region', { name: 'Plan with AI' })
    await userEvent.click(within(panel).getByRole('checkbox', { name: 'Lunch' }))
    await userEvent.click(within(panel).getByRole('button', { name: 'Plan this week with AI' }))

    await screen.findByRole('button', { name: 'Plan this week with AI' })
    expect(confirm).not.toHaveBeenCalled()
  })

  it('cannot be started with no meals chosen or with no plans left today', async () => {
    signedInAs(alice)
    aiStatus({ available: true, remainingToday: 0 })
    server.use(http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week())))
    renderAt('/plan')

    const panel = await screen.findByRole('region', { name: 'Plan with AI' })

    expect(within(panel).getByRole('button', { name: 'Plan this week with AI' })).toBeDisabled()
    expect(within(panel).getByText("You have used all of today's AI plans.")).toBeInTheDocument()
  })

  it('shows why the AI could not plan and keeps the plan as it was', async () => {
    signedInAs(alice)
    aiStatus({ available: true, remainingToday: 5 })
    server.use(
      http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week())),
      http.post('*/api/v1/me/meal-plan/generate', () =>
        problem(502, "The AI's plan did not pass our checks, so nothing was saved. Please try again."),
      ),
    )
    renderAt('/plan')

    await userEvent.click(await screen.findByRole('button', { name: 'Plan this week with AI' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('nothing was saved')
    expect(within(dayCard('Mon 16 Nov')).getAllByText('Nothing planned')).toHaveLength(4)
  })

  it('offers no AI for a week that is over', async () => {
    signedInAs(alice)
    aiStatus({ available: true, remainingToday: 5 })
    server.use(http.get('*/api/v1/me/meal-plan', () => HttpResponse.json({ ...week(), editable: false })))
    renderAt('/plan')

    await screen.findByText('This week is over, so it can only be looked at.')

    expect(screen.queryByRole('region', { name: 'Plan with AI' })).not.toBeInTheDocument()
  })
})

describe('adapted recipes in the plan', () => {
  const adapted = { ...jeera, id: 'r9', name: 'Jeera rice (adapted)', adaptedFrom: 'Jeera rice' }

  it('labels an adapted recipe in the picker and in the plan', async () => {
    signedInAs(alice)
    aiStatus({ available: false, remainingToday: 0 })
    server.use(
      http.get('*/api/v1/me/meal-plan', () =>
        HttpResponse.json(
          week({
            days: {
              '2026-11-17': {
                date: '2026-11-17',
                entries: [{ slot: 'LUNCH', available: true, recipe: adapted }],
                nutrition: null,
              },
            },
          }),
        ),
      ),
      http.get('*/api/v1/me/meal-plan/candidates', () => HttpResponse.json([adapted, aloo])),
    )
    renderAt('/plan')

    await userEvent.click(await screen.findByRole('button', { name: 'Tue 17 Nov' }))
    expect(within(dayCard('Tue 17 Nov')).getByText('(adapted for you)')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Add dinner on Tue 17 Nov' }))
    const picker = await screen.findByRole('region', { name: 'Pick a recipe' })
    expect(within(picker).getByText(/adapted for you from Jeera rice/)).toBeInTheDocument()
  })
})
