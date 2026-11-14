import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { describe, expect, it } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'
import { addDays } from './dates'

const MONDAY = '2026-11-16'
const jeera = {
  id: 'r1',
  name: 'Jeera rice',
  cuisine: 'North Indian',
  difficulty: 'EASY',
  totalMinutes: 25,
  servings: 2,
  dietTags: ['VEGETARIAN'],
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
  return screen.getByRole('listitem', { name: label })
}

describe('plan page', () => {
  it('shows the seven days with what is planned and the day nutrition', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/me/meal-plan', () => HttpResponse.json(week({ days: { '2026-11-18': lunchOn('2026-11-18') } }))))
    renderAt('/plan')

    const wednesday = await screen.findByRole('listitem', { name: /Wed 18 Nov/ })
    expect(within(wednesday).getByRole('link', { name: 'Jeera rice' })).toHaveAttribute('href', '/recipes/r1')
    expect(within(wednesday).getByText(/25 min · 343.8 kcal/)).toBeInTheDocument()
    expect(within(wednesday).getByText(/One serving of each: 343.8 kcal · protein 5.6 g · carbohydrate 62.4 g · fat 8 g/)).toBeInTheDocument()
    expect(within(dayCard('Mon 16 Nov')).getAllByText('Nothing planned')).toHaveLength(4)
    expect(screen.getAllByRole('listitem', { name: /\w{3} \d+ Nov/ })).toHaveLength(7)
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

    await userEvent.click(await screen.findByRole('button', { name: 'Add lunch on Tue 17 Nov' }))
    const picker = await screen.findByRole('region', { name: 'Pick a recipe' })
    await userEvent.type(within(picker).getByLabelText('Filter by name'), 'jeera')
    expect(within(picker).queryByText('Aloo chana')).not.toBeInTheDocument()
    await userEvent.click(within(picker).getByRole('button', { name: /Jeera rice/ }))

    expect(await within(dayCard('Tue 17 Nov')).findByRole('link', { name: 'Jeera rice' })).toBeInTheDocument()
    expect(sent).toEqual({ date: '2026-11-17', slot: 'LUNCH', recipeId: 'r1' })
    expect(screen.queryByRole('region', { name: 'Pick a recipe' })).not.toBeInTheDocument()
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
    expect(screen.getByRole('link', { name: 'change your preferences' })).toHaveAttribute('href', '/profile')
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

    const thursday = await screen.findByRole('listitem', { name: /Thu 19 Nov/ })
    expect(within(thursday).getByText('This recipe is no longer available.')).toBeInTheDocument()
    expect(within(thursday).queryByText(/One serving of each/)).not.toBeInTheDocument()
  })

  it('tells someone with no family to ask for a join link', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/me/meal-plan', () => problem(404, 'You are not part of a family yet.')))
    renderAt('/plan')

    expect(await screen.findByText('You are not in a family yet')).toBeInTheDocument()
  })
})
