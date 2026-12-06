import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'

const card = (n: number) => ({
  id: `r${n}`,
  name: `Recipe ${n}`,
  kind: 'MEAL',
  cuisine: 'North Indian',
  difficulty: 'EASY',
  totalMinutes: 20 + n,
  servings: 2,
  dietTags: ['VEGETARIAN'],
  attributeOptionIds: [],
  kcalPerServing: 340,
  approximate: false,
})
const pick = (n: number) => ({ recipe: card(n), reasons: ['Vegetarian', `${20 + n} min`, 'Not in your recent plans'] })
const recommendation = (over: object = {}) => ({
  date: '2026-11-16',
  slot: 'DINNER',
  slotFilled: false,
  picks: [1, 2, 3, 4, 5, 6].map(pick),
  ...over,
})

const inFamily = () =>
  server.use(http.get('*/api/v1/family', () => HttpResponse.json({ id: 'f1', name: 'Sharma', role: 'FAMILY_MEMBER' })))
const recommendations = (body: object) =>
  server.use(http.get('*/api/v1/me/meal-plan/recommendations', () => HttpResponse.json(body)))

beforeEach(() => {
  vi.useFakeTimers({ toFake: ['Date'] })
  vi.setSystemTime(new Date('2026-11-16T10:00:00Z'))
  signedInAs(alice)
})
afterEach(() => {
  vi.useRealTimers()
})

describe('what should I eat next', () => {
  it('shows three picks with their reasons for the next slot', async () => {
    inFamily()
    recommendations(recommendation())
    renderAt('/')

    const section = await screen.findByRole('region', { name: 'What should I eat next?' })
    expect(await within(section).findByText('For dinner today.')).toBeInTheDocument()
    expect(within(section).getAllByRole('listitem')).toHaveLength(3)
    expect(within(section).getByRole('link', { name: 'Recipe 1' })).toHaveAttribute('href', '/recipes/r1')
    expect(within(section).getByText('Vegetarian · 21 min · Not in your recent plans')).toBeInTheDocument()
    expect(within(section).getAllByRole('button', { name: 'Add to dinner today' })).toHaveLength(3)
  })

  it('shows the other picks on request and wraps around', async () => {
    inFamily()
    recommendations(recommendation())
    renderAt('/')

    await screen.findByRole('link', { name: 'Recipe 1' })
    await userEvent.click(screen.getByRole('button', { name: 'Show other picks' }))
    expect(screen.getByRole('link', { name: 'Recipe 4' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Recipe 1' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Show other picks' }))
    expect(screen.getByRole('link', { name: 'Recipe 1' })).toBeInTheDocument()
  })

  it('adds a pick to the slot it was suggested for and says so', async () => {
    inFamily()
    recommendations(recommendation({ date: '2026-11-17', slot: 'BREAKFAST' }))
    let sent: unknown
    server.use(
      http.put('*/api/v1/me/meal-plan/entries', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({ weekStart: '2026-11-16', editable: true, days: [] })
      }),
    )
    renderAt('/')

    const buttons = await screen.findAllByRole('button', { name: 'Add to breakfast tomorrow' })
    await userEvent.click(buttons[0]!)

    expect(await screen.findByRole('status')).toHaveTextContent('Added to breakfast tomorrow')
    expect(sent).toEqual({ date: '2026-11-17', slot: 'BREAKFAST', recipeId: 'r1' })
    expect(screen.getAllByRole('button', { name: 'Add to breakfast tomorrow' })).toHaveLength(2)
  })

  it('warns that adding replaces what is already planned', async () => {
    inFamily()
    recommendations(recommendation({ slotFilled: true }))
    renderAt('/')

    expect(await screen.findByText(/You already planned this slot; adding replaces it\./)).toBeInTheDocument()
  })

  it('shows a retryable message when adding fails', async () => {
    inFamily()
    recommendations(recommendation())
    server.use(http.put('*/api/v1/me/meal-plan/entries', () => problem(400, 'This recipe does not fit your food preferences.')))
    renderAt('/')

    await userEvent.click((await screen.findAllByRole('button', { name: 'Add to dinner today' }))[0]!)

    expect(await screen.findByRole('alert')).toHaveTextContent('We could not add that to your plan')
    expect(screen.getAllByRole('button', { name: 'Add to dinner today' })).toHaveLength(3)
  })

  it('points to the food preferences when nothing fits', async () => {
    inFamily()
    recommendations(recommendation({ picks: [] }))
    renderAt('/')

    expect(await screen.findByText(/No recipes fit your preferences yet/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Change your food preferences' })).toHaveAttribute('href', '/account/food')
    expect(screen.queryByRole('button', { name: 'Show other picks' })).not.toBeInTheDocument()
  })

  it('says when the suggestions could not be loaded', async () => {
    inFamily()
    server.use(http.get('*/api/v1/me/meal-plan/recommendations', () => problem(500, 'Something went wrong.')))
    renderAt('/')

    expect(await screen.findByText('We could not load suggestions.')).toBeInTheDocument()
  })

  it('does not appear for someone without a family', async () => {
    server.use(http.get('*/api/v1/family', () => problem(404, 'You are not part of a family.')))
    renderAt('/')

    expect(await screen.findByText('You are not in a family yet')).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'What should I eat next?' })).not.toBeInTheDocument()
  })
})
