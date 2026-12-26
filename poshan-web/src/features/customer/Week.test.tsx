import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Schemas } from '@/services/api/contract'
import { answers, customerHas, stew, subscription, week, weekMeal } from '@/test/customer'
import { alice, commercialService, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'

const PAGE = '/week?week=2027-01-04'
const showWeek = (view: Schemas['WeekView']) => answers('/me/weeks/2027-01-04', [view])
const day = async (name: string) => within(await screen.findByRole('region', { name }))

afterEach(() => vi.restoreAllMocks())
beforeEach(() => {
  commercialService(true)
  signedInAs(alice)
  customerHas()
  answers('/me/subscriptions', [subscription()])
  answers('/me/meal-problems', [])
})

describe('My week', () => {
  it('shows Monday to Sunday with price, delivery time and until when it can be changed', async () => {
    showWeek(week())
    renderAt(PAGE)
    const monday = await day('Monday 4 January')

    expect(monday.getByText('Oats with yoghurt')).toBeInTheDocument()
    expect(monday.getByText('€8.90')).toBeInTheDocument()
    expect(monday.getAllByText(/Sunday 3 January, 17:00–20:00/)).toHaveLength(2)
    expect(monday.getAllByText('Kitchen: to be assigned')).toHaveLength(2)
    expect((await day('Sunday 10 January')).getByText('No meals on this day.')).toBeInTheDocument()
    expect(screen.getByText(/You can change this week until Thursday 31 December at 12:00/)).toBeInTheDocument()
    expect(screen.getByText('€16.90')).toBeInTheDocument()
  })

  it('shows an Indian week in rupees and Indian time', async () => {
    answers('/me/subscriptions', [subscription({ market: 'IN' })])
    showWeek(
      week({
        market: 'IN',
        lockAt: '2026-12-31T06:30:00Z',
        totalCents: 150_000,
        meals: [
          weekMeal({ priceCents: 18_000, expectedFrom: '2027-01-03T11:30:00Z', expectedUntil: '2027-01-03T15:30:00Z' }),
        ],
      }),
    )
    renderAt(PAGE)
    const monday = await day('Monday 4 January')

    expect(monday.getByText('₹180.00')).toBeInTheDocument()
    expect(monday.getByText(/Sunday 3 January, 17:00–21:00/)).toBeInTheDocument()
    expect(screen.getByText('₹1,500.00')).toBeInTheDocument()
    expect(screen.getByText(/You can change this week until Thursday 31 December at 12:00/)).toBeInTheDocument()
  })

  it('says when a fixed Indian week is charged, and does not call the payment missing', async () => {
    answers('/me/subscriptions', [subscription({ market: 'IN' })])
    showWeek(
      week({
        market: 'IN',
        status: 'LOCKED',
        changeable: false,
        lockAt: '2026-12-30T06:30:00Z',
        chargeAt: '2026-12-31T06:45:00Z',
        totalCents: 150_000,
      }),
    )
    renderAt(PAGE)

    expect(await screen.findByText('We charge ₹1,500.00 on Thursday 31 December at 12:15 or shortly after.')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: /pay/i })).not.toBeInTheDocument()
  })

  it('starts with the first paid week when nothing comes this week', async () => {
    const asked: string[] = []
    answers('/me/subscriptions', [subscription({ startWeek: '2999-01-07' })])
    server.use(
      http.get('*/api/v1/me/weeks/:monday', ({ params }) => {
        asked.push(String(params.monday))
        return HttpResponse.json([])
      }),
    )
    renderAt('/week')

    expect(await screen.findByText('Nothing is planned for this week.')).toBeInTheDocument()
    expect(asked).toEqual(['2999-01-07'])
  })

  it('shows who cooks and brings a meal, and the code for the driver', async () => {
    showWeek(
      week({
        status: 'PAID',
        paid: true,
        changeable: false,
        meals: [
          weekMeal({
            status: 'OUT_FOR_DELIVERY',
            kitchen: 'Bob Kitchen',
            courier: 'East Couriers',
            driver: 'Dora',
            expectedAt: '2027-01-03T17:10:00Z',
            handoverCode: '4711',
            changed: true,
          }),
        ],
      }),
    )
    renderAt(PAGE)
    const monday = await day('Monday 4 January')

    expect(monday.getByText('On the way')).toBeInTheDocument()
    expect(monday.getByText('Kitchen: Bob Kitchen')).toBeInTheDocument()
    expect(monday.getByText('Delivery: East Couriers, Dora')).toBeInTheDocument()
    expect(monday.getByText(/Expected at 18:10/)).toBeInTheDocument()
    expect(monday.getByText('4711')).toBeInTheDocument()
    expect(monday.getByText('Changed')).toBeInTheDocument()
    expect(monday.queryByRole('button', { name: /Skip/ })).not.toBeInTheDocument()
    expect(screen.getByText(/This week is fixed/)).toBeInTheDocument()
  })

  it('says why a meal does not come', async () => {
    showWeek(week({ meals: [weekMeal({ status: 'FAILED', reason: 'KITCHEN_FAILED' })] }))
    renderAt(PAGE)

    expect((await day('Monday 4 January')).getByText('The kitchen could not cook it.')).toBeInTheDocument()
  })

  it('skips a meal, takes that back, and skips a whole day', async () => {
    showWeek(week())
    const called: string[] = []
    const change = (method: 'post' | 'delete', path: string, after: Schemas['WeekView']) =>
      server.use(
        http[method](`*/api/v1/me/meals/${path}`, () => {
          called.push(`${method} ${path}`)
          showWeek(after)
          return HttpResponse.json(after)
        }),
      )
    const skipped = weekMeal({ status: 'SKIPPED', reason: 'CUSTOMER' })
    change('post', 'm1/skip', week({ meals: [skipped], totalCents: 800 }))
    change('delete', 'm1/skip', week())
    change('post', 'm0/skip-day', week({ meals: [skipped], totalCents: 0 }))
    renderAt(PAGE)

    await userEvent.click(await screen.findByRole('button', { name: 'Skip Lentils with rice' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Take back: Lentils with rice' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Skip all of Monday' }))

    await waitFor(() => expect(called).toEqual(['post m1/skip', 'delete m1/skip', 'post m0/skip-day']))
  })

  it('does not offer to take back a meal that no delivery time is early enough for', async () => {
    showWeek(week({ meals: [weekMeal({ status: 'SKIPPED', reason: 'CUSTOMER', window: null })] }))
    renderAt(PAGE)
    await day('Monday 4 January')

    expect(screen.queryByRole('button', { name: /Take back/ })).not.toBeInTheDocument()
  })

  it('shows the new price of the week before a swap is made', async () => {
    showWeek(week())
    answers('/me/meals/m1/swaps', [stew])
    let wanted: unknown
    server.use(
      http.post('*/api/v1/me/meals/m1/swap', async ({ request }) => {
        wanted = await request.json()
        return HttpResponse.json(week())
      }),
    )
    renderAt(PAGE)
    await userEvent.click(await screen.findByRole('button', { name: 'Swap Lentils with rice' }))

    expect(await screen.findByText('New total for the week: €16.50')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Take Lentil stew' }))
    await expect.poll(() => wanted).toEqual({ mealId: 'stew' })
    await waitFor(() => expect(screen.queryByRole('button', { name: 'Take Lentil stew' })).not.toBeInTheDocument())
  })

  it('shows the reason when the server refuses a change', async () => {
    showWeek(week())
    server.use(http.post('*/api/v1/me/meals/m1/skip', () => problem(409, 'This week has been fixed.')))
    renderAt(PAGE)
    await userEvent.click(await screen.findByRole('button', { name: 'Skip Lentils with rice' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('This week has been fixed.')
  })

  it('sends a problem with a photo, and never puts the words into the address', async () => {
    showWeek(week({ changeable: false, meals: [weekMeal({ status: 'DELIVERED', deliveredAt: '2027-01-03T17:20:00Z' })] }))
    // The test environment cannot send files, so this looks at what the page hands to the browser.
    const fetched = vi.spyOn(globalThis, 'fetch')
    server.use(
      http.post('*/api/v1/me/meals/m1/problem', () => {
        answers('/me/meal-problems', [
          {
            id: 'x1',
            customerMealId: 'm1',
            meal: 'Lentils with rice',
            description: 'It was cold.',
            photoPresent: true,
            status: 'OPEN',
            createdAt: '2027-01-03T18:00:00Z',
          },
        ])
        return HttpResponse.json({}, { status: 201 })
      }),
    )
    renderAt(PAGE)
    await userEvent.click(await screen.findByRole('button', { name: 'Report a problem with Lentils with rice' }))
    await userEvent.type(screen.getByLabelText('What was wrong?'), 'It was cold.')
    await userEvent.upload(screen.getByLabelText('Photo (optional)'), new File(['x'], 'meal.png', { type: 'image/png' }))
    await userEvent.click(screen.getByRole('button', { name: 'Send' }))

    expect(await screen.findByText('You reported a problem. We are looking into it.')).toBeInTheDocument()
    const [url, init] = fetched.mock.calls.find(([path]) => String(path).endsWith('/problem')) ?? []
    const form = init?.body as FormData
    expect(url).toBe('/api/v1/me/meals/m1/problem')
    expect(form.get('description')).toBe('It was cold.')
    expect((form.get('file') as File).name).toBe('meal.png')
    expect(new Headers(init?.headers).has('Content-Type')).toBe(false)
  })

  it('shows the answer to a reported problem', async () => {
    showWeek(week({ changeable: false, meals: [weekMeal({ status: 'DELIVERED' })] }))
    answers('/me/meal-problems', [
      {
        id: 'x1',
        customerMealId: 'm1',
        meal: 'Lentils with rice',
        description: 'It was cold.',
        photoPresent: false,
        status: 'DECIDED',
        refundPercent: 50,
        answer: 'We are sorry.',
        createdAt: '2027-01-03T18:00:00Z',
      },
    ])
    renderAt(PAGE)

    expect(await screen.findByText(/We are sorry\. We refund 50 % of the price\./)).toBeInTheDocument()
  })

  it('shows nutrition of the day and the week, and says what is incomplete', async () => {
    showWeek(week())
    renderAt(PAGE)
    const monday = await day('Monday 4 January')

    expect(monday.getByText(/Energy: 1,025 kcal/)).toBeInTheDocument()
    const average = within(screen.getByRole('table', { name: /Average per day/ }))
    expect(average.getByRole('row', { name: /Fibre Not available/ })).toHaveTextContent('Oats with yoghurt, Lentils with rice')
  })

  it('keeps the last known state when the server cannot be reached', async () => {
    showWeek(week())
    renderAt(PAGE)
    await day('Monday 4 January')
    server.use(http.get('*/api/v1/me/weeks/2027-01-04', () => problem(503, 'Down')))
    await userEvent.click(screen.getByRole('button', { name: 'Update' }))

    expect(await screen.findByText(/could not be updated.*Last state from \d\d:\d\d/, {}, { timeout: 4000 })).toBeInTheDocument()
    expect(screen.getByText('Oats with yoghurt')).toBeInTheDocument()
  })

  it('points to the open payment, and to the plans without a subscription', async () => {
    answers('/me/subscriptions', [subscription({ status: 'PAST_DUE', payment: { status: 'DECLINED', actionUrl: null } })])
    showWeek(week())
    const { unmount } = renderAt(PAGE)
    expect(await screen.findByRole('link', { name: 'Pay now' })).toHaveAttribute('href', '/subscription')
    unmount()

    answers('/me/subscriptions', [])
    renderAt('/week')
    expect(await screen.findByText('You have no subscription at the moment.')).toBeInTheDocument()
  })
})
