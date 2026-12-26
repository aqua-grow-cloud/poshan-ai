import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { answers, meal, oats, plan } from '@/test/customer'
import { alice, commercialService, problem, renderAt, signedInAs, signedOut } from '@/test/render'
import { server } from '@/test/server'

async function check(postcode: string) {
  await userEvent.type(await screen.findByLabelText('Your postcode'), postcode)
  await userEvent.click(screen.getByRole('button', { name: 'Check' }))
}

describe('Discover', () => {
  beforeEach(() => {
    commercialService(true)
    signedOut()
    answers('/menu/plans', [plan()])
  })

  it('shows what a visitor needs to compare plans', async () => {
    answers('/menu/plans', [plan(), plan({ planId: 'p2', name: 'Vegan week', diet: 'VEGAN', weeklyPriceCents: 3000 })])
    renderAt('/discover')

    const card = within(await screen.findByRole('article', { name: 'Vegetarian week' }))
    expect(card.getByText('€28.80')).toBeInTheDocument()
    expect(card.getByText('4 meals')).toBeInTheDocument()
    expect(card.getByText('€7.20')).toBeInTheDocument()
    expect(card.getByText('1,024 kcal')).toBeInTheDocument()
    expect(card.getByText('Breakfast, Lunch')).toBeInTheDocument()
    expect(card.getByText(/Sample Nutrition/)).toBeInTheDocument()
    expect(screen.getByRole('article', { name: 'Vegan week' })).toBeInTheDocument()
  })

  it('shows each plan in the money of its country', async () => {
    answers('/menu/plans', [plan(), plan({ planId: 'p2', name: 'Hyderabad week', market: 'IN', weeklyPriceCents: 72_000 })])
    renderAt('/discover')

    const card = within(await screen.findByRole('article', { name: 'Hyderabad week' }))
    expect(card.getByText('₹720.00')).toBeInTheDocument()
    expect(card.getByText('₹180.00')).toBeInTheDocument()
    expect(screen.getByText('€28.80')).toBeInTheDocument()
  })

  it('shows no price at all while the currency is not known', async () => {
    server.use(http.get('*/api/v1/markets', () => problem(500, 'Broken')))
    renderAt('/discover')

    expect(await screen.findByRole('alert', {}, { timeout: 4000 })).toHaveTextContent('We could not reach Poshan AI')
    expect(screen.queryByText(/28.80/)).not.toBeInTheDocument()
  })

  it('asks the server only about a postcode that can exist', async () => {
    renderAt('/discover')
    await check('701')

    expect(await screen.findByText('A postcode in Germany looks like 70173.')).toBeInTheDocument()
  })

  it('says that we deliver and shows only the plans for that postcode', async () => {
    answers('/coverage', { market: 'DE', postcode: '70173', covered: true, areaId: 'a1' })
    server.use(
      http.get('*/api/v1/menu/plans', ({ request }) =>
        HttpResponse.json(new URL(request.url).searchParams.get('postcode') === '70173' ? [plan({ name: 'Local week' })] : []),
      ),
    )
    renderAt('/discover')
    await check('70173')

    expect(await screen.findByText('We deliver to 70173.')).toBeInTheDocument()
    expect(await screen.findByRole('article', { name: 'Local week' })).toBeInTheDocument()
  })

  it('offers no plan where we do not deliver, and asks a visitor to sign in to be told', async () => {
    answers('/coverage', { market: 'DE', postcode: '10115', covered: false, areaId: null })
    renderAt('/discover?postcode=10115')

    expect(await screen.findByText('We do not deliver to 10115 yet.')).toBeInTheDocument()
    expect(screen.queryByRole('article')).not.toBeInTheDocument()
    expect(screen.getByText(/Sign in and we will tell you/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Tell me when you deliver here' })).not.toBeInTheDocument()
  })

  it('remembers a customer who wants to be told when the area opens', async () => {
    signedInAs(alice)
    answers('/coverage', { market: 'DE', postcode: '10115', covered: false, areaId: null })
    let asked: unknown
    server.use(
      http.post('*/api/v1/coverage/requests', async ({ request }) => {
        asked = await request.json()
        return new HttpResponse(null, { status: 204 })
      }),
    )
    renderAt('/discover?postcode=10115')
    await userEvent.click(await screen.findByRole('button', { name: 'Tell me when you deliver here' }))

    expect(await screen.findByText('We will send you an email when we deliver to 10115.')).toBeInTheDocument()
    expect(asked).toEqual({ market: 'DE', postcode: '10115' })
  })

  it('says so when plans cannot be loaded', async () => {
    server.use(http.get('*/api/v1/menu/plans', () => problem(500, 'Broken')))
    renderAt('/discover')

    expect(await screen.findByRole('alert', {}, { timeout: 4000 })).toHaveTextContent('This could not be loaded')
  })
})

describe('A plan', () => {
  beforeEach(() => {
    commercialService(true)
    signedOut()
  })

  it('shows every day with its meals, prices and nutrition', async () => {
    answers('/menu/plans/p1', plan())
    renderAt('/discover/plans/p1')

    expect(await screen.findByRole('heading', { name: 'Vegetarian week' })).toBeInTheDocument()
    const monday = within(screen.getByRole('region', { name: 'Monday' }))
    expect(monday.getByRole('link', { name: 'Oats with yoghurt' })).toHaveAttribute('href', '/discover/meals/oats')
    expect(monday.getByText('€8.90')).toBeInTheDocument()
    expect(monday.getByText('Contains: Cereals with gluten, Milk')).toBeInTheDocument()
    expect(monday.getByText(/Or swap for: Lentil stew/)).toBeInTheDocument()
    expect(monday.getByText(/1,024 kcal/)).toBeInTheDocument()
    expect(monday.getByText(/Fibre: not available/)).toBeInTheDocument()
  })

  it('says when a plan is not on offer any more', async () => {
    server.use(http.get('*/api/v1/menu/plans/p9', () => problem(404, 'This plan is not available.')))
    renderAt('/discover/plans/p9')

    expect(await screen.findByRole('alert')).toHaveTextContent('This plan is not available.')
  })
})

describe('Meals', () => {
  beforeEach(() => {
    commercialService(true)
    signedOut()
  })

  it('sends the filters to the server and lists what it finds', async () => {
    let query = new URLSearchParams()
    server.use(
      http.get('*/api/v1/menu/meals', ({ request }) => {
        query = new URL(request.url).searchParams
        return HttpResponse.json({ meals: query.get('category') ? [oats] : [oats, meal()], removedMost: null })
      }),
    )
    renderAt('/discover/meals')
    expect(await screen.findByRole('link', { name: 'Lentils with rice' })).toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText('Meal'), 'Breakfast')
    await userEvent.selectOptions(screen.getByLabelText('Diet'), 'Vegetarian')
    await userEvent.click(screen.getByText('Leave out allergens'))
    await userEvent.click(screen.getByRole('checkbox', { name: 'Eggs' }))
    await userEvent.click(screen.getByRole('checkbox', { name: 'Fish' }))

    await expect.poll(() => query.getAll('without')).toEqual(['EGGS', 'FISH'])
    expect(query.get('category')).toBe('BREAKFAST')
    expect(query.get('diet')).toBe('VEGETARIAN')
    expect(screen.queryByRole('link', { name: 'Lentils with rice' })).not.toBeInTheDocument()
  })

  it('names the filter that removed the most when nothing is left', async () => {
    answers('/menu/meals', { meals: [], removedMost: 'maxKcal' })
    renderAt('/discover/meals')

    expect(await screen.findByText(/No meal fits.*the energy limit/)).toBeInTheDocument()
  })

  it('shows allergens, nutrition, ingredients and price of a meal, and never a missing value as zero', async () => {
    answers('/menu/meals/oats', oats)
    renderAt('/discover/meals/oats')

    expect(await screen.findByRole('heading', { name: 'Oats with yoghurt' })).toBeInTheDocument()
    expect(screen.getByText('€5.50')).toBeInTheDocument()
    expect(within(screen.getByRole('region', { name: 'Allergens' })).getByText('Cereals with gluten, Milk')).toBeInTheDocument()
    expect(screen.getByText('Oats, Yoghurt')).toBeInTheDocument()
    const nutrition = within(screen.getByRole('table', { name: /Nutrition/ }))
    expect(nutrition.getByRole('row', { name: 'Energy 512 kcal' })).toBeInTheDocument()
    expect(nutrition.getByRole('row', { name: 'Fibre Not available' })).toBeInTheDocument()
  })

  it('does not promise that a meal without listed allergens is safe', async () => {
    answers('/menu/meals/dal', meal())
    renderAt('/discover/meals/dal')

    const allergens = within(await screen.findByRole('region', { name: 'Allergens' }))
    expect(allergens.getByText('None of the 14 main allergens is an ingredient.')).toBeInTheDocument()
    expect(allergens.getByText(/Traces are possible/)).toBeInTheDocument()
  })
})
