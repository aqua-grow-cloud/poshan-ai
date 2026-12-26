import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import type { Schemas } from '@/services/api/contract'
import { answers, cells, customerHas, meal, plan, preview, subscription } from '@/test/customer'
import { alice, commercialService, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'
import { redirectTo } from '@/utils/navigation'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

type Order = Schemas['CheckoutRequest']

/** The server as this customer sees it: the preview answers whatever the order is, every order is kept. */
function shop(answer: (order: Order) => Schemas['CheckoutPreview'] = () => preview()) {
  const previewed: Order[] = []
  server.use(
    http.post('*/api/v1/me/subscriptions/preview', async ({ request }) => {
      const order = (await request.json()) as Order
      previewed.push(order)
      return HttpResponse.json(answer(order))
    }),
  )
  return previewed
}

function orders(answer: () => Response) {
  const sent: Schemas['SubscribeRequest'][] = []
  server.use(
    http.post('*/api/v1/me/subscriptions', async ({ request }) => {
      sent.push((await request.json()) as Schemas['SubscribeRequest'])
      return answer()
    }),
  )
  return sent
}

beforeEach(() => {
  vi.mocked(redirectTo).mockClear()
  commercialService(true)
  signedInAs(alice)
  customerHas()
  answers('/menu/plans/p1', plan())
  answers('/me/subscriptions', [])
  answers('/me/subscriptions/start-weeks', ['2027-01-04', '2027-01-11'])
})
afterEach(() => localStorage.clear())

const pay = () => screen.findByRole('button', { name: 'Order and pay €16.90' })

describe('The order page', () => {
  it('sends what was chosen and shows price, renewal and how to cancel before the pay button', async () => {
    const previewed = shop()
    renderAt('/subscribe?plan=p1')
    const button = await pay()

    expect(previewed.at(-1)).toEqual({
      planId: 'p1',
      categories: ['BREAKFAST', 'LUNCH'],
      days: ['MONDAY', 'TUESDAY'],
      windows: ['EVENING_BEFORE'],
      portions: 1,
      startWeek: '2027-01-04',
      choices: [],
    })
    const terms = screen.getByText(/renews every week/)
    expect(terms).toHaveTextContent('Thursday 7 January')
    expect(terms.compareDocumentPosition(button)).toBe(Node.DOCUMENT_POSITION_FOLLOWING)
    const summary = within(screen.getByRole('region', { name: 'Price' }))
    expect(summary.getByText('€14.40')).toBeInTheDocument()
    expect(summary.getByText('€2.50')).toBeInTheDocument()
    expect(summary.getByText(/€1.11/)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('checkbox', { name: 'Tuesday' }))
    await userEvent.click(screen.getByRole('checkbox', { name: /midday/ }))
    await userEvent.selectOptions(screen.getByLabelText('Portions of each meal'), '2')
    await userEvent.selectOptions(screen.getByLabelText('First week'), '2027-01-11')
    await expect
      .poll(() => previewed.at(-1))
      .toMatchObject({ days: ['MONDAY'], windows: ['EVENING_BEFORE', 'MIDDAY'], portions: 2, startWeek: '2027-01-11' })
  })

  it('charges an Indian order in rupees and names the last moment in Indian time', async () => {
    answers('/menu/plans/p1', plan({ market: 'IN' }))
    shop(() => preview({ totalCents: 169_000, cancelBy: '2027-01-07T06:30:00Z' }))
    renderAt('/subscribe?plan=p1')

    expect(await screen.findByRole('button', { name: 'Order and pay ₹1,690.00' })).toBeInTheDocument()
    const renewal = screen.getByText(/renews every week/)
    expect(renewal).toHaveTextContent('Thursday 7 January at 12:00')
    expect(renewal).toHaveTextContent('we email you the amount and the time at least 24 hours before we charge it')
  })

  it('asks for the terms of the country only when they were not accepted yet', async () => {
    answers('/menu/plans/p1', plan({ market: 'IN' }))
    shop(() => preview({ termsToAccept: 'IN-2026-12-draft2' }))
    const sent = orders(() => HttpResponse.json(subscription(), { status: 201 }))
    renderAt('/subscribe?plan=p1')

    const button = await screen.findByRole('button', { name: /Order and pay/ })
    const terms = screen.getByRole('checkbox', { name: 'I accept the terms for India.' })
    expect(terms).not.toBeChecked()
    expect(button).toBeDisabled()
    await userEvent.click(terms)
    await userEvent.click(button)

    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]?.acceptedTerms).toBe('IN-2026-12-draft2')
  })

  it('does not ask again for terms that were accepted', async () => {
    shop()
    renderAt('/subscribe?plan=p1')

    expect(await pay()).toBeEnabled()
    expect(screen.queryByRole('checkbox', { name: /accept the terms/ })).not.toBeInTheDocument()
  })

  it('promises no notice where none is sent', async () => {
    shop()
    renderAt('/subscribe?plan=p1')

    expect(await screen.findByText(/renews every week/)).toHaveTextContent('we charge each week when it is fixed')
    expect(screen.queryByText(/24 hours before/)).not.toBeInTheDocument()
  })

  it('does not ask for a price while nothing is chosen', async () => {
    shop()
    renderAt('/subscribe?plan=p1')
    await pay()
    await userEvent.click(screen.getByRole('checkbox', { name: 'Monday' }))
    await userEvent.click(screen.getByRole('checkbox', { name: 'Tuesday' }))

    expect(await screen.findByText('Choose at least one day.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Order and pay/ })).not.toBeInTheDocument()
  })

  it('stops payment at a conflict until the meal is swapped or left out', async () => {
    const conflict = { ...cells[1], problem: 'WISHES' } as Schemas['CheckoutCell']
    const previewed = shop((order) =>
      order.choices.length === 0 ? preview({ cells: [cells[0] as Schemas['CheckoutCell'], conflict], payable: false }) : preview(),
    )
    renderAt('/subscribe?plan=p1')

    expect(await screen.findByText('This does not fit your food wishes.')).toBeInTheDocument()
    expect(screen.getByText(/1 meal does not fit/)).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /Order and pay/ })).toBeDisabled()

    await userEvent.selectOptions(screen.getByLabelText('Lunch, Monday 4 January'), 'stew')
    await expect.poll(() => previewed.at(-1)?.choices).toEqual([{ weekday: 'MONDAY', category: 'LUNCH', mealId: 'stew' }])
    expect(await pay()).toBeEnabled()

    await userEvent.selectOptions(screen.getByLabelText('Lunch, Monday 4 January'), 'Leave out')
    await expect.poll(() => previewed.at(-1)?.choices).toEqual([{ weekday: 'MONDAY', category: 'LUNCH', mealId: null }])
  })

  it('leaves out every meal with a problem at once', async () => {
    const conflicts = cells.map((cell) => ({ ...cell, problem: 'NO_WINDOW' as const, window: null }))
    const previewed = shop((order) =>
      order.choices.length === 0
        ? preview({ cells: conflicts as unknown as Schemas['CheckoutCell'][], payable: false })
        : preview(),
    )
    renderAt('/subscribe?plan=p1')
    await userEvent.click(await screen.findByRole('button', { name: 'Leave out all of them' }))

    await expect.poll(() => previewed.at(-1)?.choices.map((choice) => choice.mealId)).toEqual([null, null])
  })

  it('offers the next week when the chosen one is fixed meanwhile', async () => {
    let locked = false
    server.use(
      http.get('*/api/v1/me/subscriptions/start-weeks', () =>
        HttpResponse.json(locked ? ['2027-01-11', '2027-01-18'] : ['2027-01-04', '2027-01-11']),
      ),
    )
    const previewed = shop()
    orders(() => {
      locked = true
      return problem(409, 'The first week can be from 2027-01-11 to 2027-01-18.')
    })
    renderAt('/subscribe?plan=p1')
    await userEvent.click(await pay())

    expect(await screen.findByText(/week of 4 January 2027 is fixed now/)).toBeInTheDocument()
    expect(screen.getByLabelText('First week')).toHaveValue('2027-01-11')
    await expect.poll(() => previewed.at(-1)?.startWeek).toBe('2027-01-11')
  })

  it('says what is missing and where to add it', async () => {
    shop(() => preview({ cells: [], blockers: ['Please save your dietary profile first.'], payable: false }))
    renderAt('/subscribe?plan=p1')

    expect(await screen.findByText('Please save your dietary profile first.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Finish getting started' })).toHaveAttribute('href', '/start')
    expect(screen.getByRole('button', { name: /Order and pay/ })).toBeDisabled()
  })

  it('sends a customer without an address to getting started', async () => {
    customerHas({ addresses: [] })
    answers('/me/subscriptions/start-weeks', [])
    renderAt('/subscribe?plan=p1')

    expect(await screen.findByRole('heading', { name: 'Getting started' })).toBeInTheDocument()
  })

  it('does not offer a second subscription', async () => {
    answers('/me/subscriptions', [subscription()])
    renderAt('/subscribe?plan=p1')

    expect(await screen.findByText('You already have a subscription')).toBeInTheDocument()
  })
})

describe('Paying', () => {
  it('orders exactly what was shown and forgets the remembered plan', async () => {
    localStorage.setItem('poshan.chosen-plan', 'p1')
    shop()
    const sent = orders(() => {
      answers('/me/subscriptions', [subscription()])
      return HttpResponse.json(subscription(), { status: 201 })
    })
    renderAt('/subscribe?plan=p1')
    await userEvent.click(await pay())

    expect(await screen.findByText('Your subscription is active')).toBeInTheDocument()
    expect(screen.getByText('ABCD-EFGH-JKLM')).toBeInTheDocument()
    expect(sent).toHaveLength(1)
    expect(sent[0]).toMatchObject({ shownTotalCents: 1690, paymentMethod: 'test-card', order: { startWeek: '2027-01-04' } })
    expect(localStorage.getItem('poshan.chosen-plan')).toBeNull()
  })

  it('goes to the bank when the payment has to be confirmed there', async () => {
    shop()
    orders(() =>
      HttpResponse.json(
        subscription({
          status: 'PENDING_PAYMENT',
          payment: { status: 'ACTION_REQUIRED', actionUrl: 'http://localhost:5173/test-bank#k1' },
        }),
        { status: 201 },
      ),
    )
    renderAt('/subscribe?plan=p1')
    await userEvent.click(await screen.findByRole('radio', { name: /asks my bank/ }))
    await userEvent.click(await pay())

    await expect.poll(() => vi.mocked(redirectTo).mock.calls).toEqual([['http://localhost:5173/test-bank#k1']])
  })

  it('lets the customer pay with another card after a refusal', async () => {
    answers('/me/subscriptions', [subscription({ status: 'PENDING_PAYMENT', payment: { status: 'DECLINED', actionUrl: null } })])
    let asked: unknown
    server.use(
      http.post('*/api/v1/me/subscriptions/s1/payment', async ({ request }) => {
        asked = await request.json()
        answers('/me/subscriptions', [subscription()])
        return HttpResponse.json(subscription())
      }),
    )
    renderAt('/subscription')

    expect(await screen.findByText('Your payment was refused')).toBeInTheDocument()
    expect(screen.getByText(/30 minutes/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Pay with this card' }))

    expect(await screen.findByText('Your subscription is active')).toBeInTheDocument()
    expect(asked).toEqual({ paymentMethod: 'test-card' })
  })

  it('finishes an order after the test bank has confirmed it', async () => {
    answers('/me/subscriptions', [subscription({ status: 'PENDING_PAYMENT', payment: { status: 'ACTION_REQUIRED', actionUrl: null } })])
    let asked: unknown
    server.use(
      http.post('*/api/v1/me/subscriptions/s1/payment', async ({ request }) => {
        asked = await request.json()
        answers('/me/subscriptions', [subscription()])
        return HttpResponse.json(subscription())
      }),
    )
    renderAt('/test-bank#k1')
    await userEvent.click(await screen.findByRole('button', { name: 'Confirm payment' }))

    expect(await screen.findByText('Your subscription is active')).toBeInTheDocument()
    expect(asked).toEqual({ paymentMethod: null })
  })

  it('shows allergens of every meal that is ordered', async () => {
    shop(() => preview({ cells: [{ ...(cells[0] as Schemas['CheckoutCell']), meal: meal({ allergens: ['CELERY'] }) }] }))
    renderAt('/subscribe?plan=p1')

    expect(await screen.findByText(/Contains: Celery/)).toBeInTheDocument()
  })
})
