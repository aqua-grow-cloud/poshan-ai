import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Schemas } from '@/services/api/contract'
import { answers } from '@/test/customer'
import { alice, commercialService, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'
import { recorded } from '@/test/work'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

const allowed = (...permissions: string[]) => answers('/me/permissions', permissions)

beforeEach(() => {
  localStorage.clear()
  sessionStorage.clear()
  commercialService(true)
  signedInAs(alice)
})

/** Keeps the addresses that were asked for. */
function searches(path: string, body: unknown) {
  const asked: URLSearchParams[] = []
  server.use(
    http.get(`*/api/v1${path}`, ({ request }) => {
      asked.push(new URL(request.url).searchParams)
      return HttpResponse.json(body as object)
    }),
  )
  return asked
}

describe('who sees what', () => {
  it.each(['figures', 'cases', 'cases/c1', 'support', 'refunds', 'pay', 'recall', 'audit'])(
    'keeps %s from staff without the permission',
    async (page) => {
      allowed('CONTENT_REVIEW')
      renderAt(`/staff/${page}`)
      expect(await screen.findByRole('alert')).toBeInTheDocument()
      expect(screen.queryByRole('heading', { level: 1, name: /figures|cases|Complaints|Refunds|pay|Recalls|Audit/ })).toBeNull()
    },
  )

  it('shows only the menu entries a person may use', async () => {
    allowed('FINANCE')
    answers('/operator/refunds', [])
    answers('/operator/undecided-payments', [])
    renderAt('/staff/refunds')
    expect(await screen.findByText('No refund is waiting.')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Partner pay' })).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Recalls' })).not.toBeInTheDocument()
  })
})

describe('urgent cases', () => {
  const urgent: Schemas['CaseView'] = {
    id: 'c1',
    kind: 'KITCHEN_PROBLEM',
    critical: true,
    cause: 'The oven is broken',
    areaId: 'a2',
    market: 'DE',
    week: '2027-01-04',
    deadline: '2027-01-04T10:00:00Z',
    minutesLeft: 90,
    meals: 2,
    unsettledMeals: 2,
    owner: null,
  }
  const detail: Schemas['CaseDetailView'] = {
    summary: urgent,
    photoPresent: false,
    meals: ['Carol', 'Dan'].map((customer, index) => ({
      customerMealId: `m${index}`,
      customer,
      name: 'Dal with rice',
      serviceDate: '2027-01-05',
      status: 'ACCEPTED',
      settled: false,
      conflict: null,
    })),
  }
  const kitchens: Schemas['KitchenOption'][] = [
    { kitchenId: 'k1', name: 'East', freePortions: 40, brokenRules: [] },
    { kitchenId: 'k2', name: 'South', freePortions: 0, brokenRules: ['is closed on that day'] },
  ]
  beforeEach(() => {
    allowed('OPERATIONS')
    answers('/operator/cases', [urgent])
    answers('/operator/cases/c1', detail)
    answers('/operator/cases/c1/kitchens', kitchens)
  })

  it('leads from the queue to a case, and somebody takes it', async () => {
    const sent = recorded('post', '/operator/cases/c1/take', {})
    renderAt('/staff/cases')
    expect(await screen.findByText('1 h 30 min left')).toBeInTheDocument()
    expect(screen.getByText('Nobody has taken it')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('link', { name: 'A kitchen has a problem' }))
    await userEvent.click(await screen.findByRole('button', { name: 'I take care of it' }))
    await waitFor(() => expect(sent).toHaveLength(1))
  })

  it('gives the meals to a kitchen that can take them', async () => {
    const sent = recorded('post', '/operator/cases/c1/reassignment', {})
    renderAt('/staff/cases/c1')
    expect(await screen.findByRole('radio', { name: /South.*is closed on that day/ })).toBeDisabled()
    expect(screen.getByRole('button', { name: 'Ask this kitchen' })).toBeDisabled()
    await userEvent.click(screen.getByRole('radio', { name: /East.*40 portions free/ }))
    await userEvent.type(screen.getByLabelText('Reason'), 'East has room')
    await userEvent.click(screen.getByRole('button', { name: 'Ask this kitchen' }))
    await waitFor(() => expect(sent).toEqual([{ kitchenId: 'k1', reason: 'East has room' }]))
  })

  it('lets the system look for a kitchen, but not when it has already found none', async () => {
    const sent = recorded('post', '/operator/cases/c1/reassignment', {})
    const { unmount } = renderAt('/staff/cases/c1')
    await userEvent.click(await screen.findByRole('radio', { name: 'Let the system look for one' }))
    await userEvent.type(screen.getByLabelText('Reason'), 'Anyone')
    await userEvent.click(screen.getByRole('button', { name: 'Ask this kitchen' }))
    await waitFor(() => expect(sent).toEqual([{ kitchenId: null, reason: 'Anyone' }]))
    unmount()

    answers('/operator/cases/c1', { ...detail, summary: { ...urgent, kind: 'NO_KITCHEN' } })
    renderAt('/staff/cases/c1')
    expect(await screen.findByRole('radio', { name: /East/ })).toBeInTheDocument()
    expect(screen.queryByRole('radio', { name: 'Let the system look for one' })).not.toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'The kitchen can go on' })).not.toBeInTheDocument()
  })

  it('asks again before it gives meals up', async () => {
    const sent = recorded('post', '/operator/cases/c1/give-up', {})
    renderAt('/staff/cases/c1')
    await userEvent.click(await screen.findByRole('button', { name: 'Give up and refund' }))
    expect(sent).toHaveLength(0)
    await userEvent.click(screen.getByRole('button', { name: 'Yes, stop 2 meals' }))
    await waitFor(() => expect(sent).toHaveLength(1))
  })

  it('shows new allergens and conflicts before a replacement is allowed', async () => {
    answers('/operator/cases/c1', {
      ...detail,
      suggestion: { replaced: 'Cream', substitute: 'Soy cream', addedAllergens: ['SOYBEANS'] },
      meals: detail.meals.map((meal, index) => (index === 0 ? { ...meal, conflict: 'Allergic to soy' } : meal)),
    })
    const sent = recorded('post', '/operator/cases/c1/substitute-approval', {})
    renderAt('/staff/cases/c1')
    expect(await screen.findByText('Soy cream instead of Cream')).toBeInTheDocument()
    expect(screen.getByText(/New allergens: Soy/)).toBeInTheDocument()
    expect(screen.getByText('Allergic to soy')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Allow the replacement' }))
    await waitFor(() => expect(sent).toHaveLength(1))
  })

  it('sends a delivery problem to the runs of its week', async () => {
    answers('/operator/cases/c1', { ...detail, summary: { ...urgent, kind: 'COURIER_BREAKDOWN' } })
    renderAt('/staff/cases/c1')
    expect(await screen.findByRole('link', { name: 'Go to the runs of this week' })).toHaveAttribute(
      'href',
      '/staff/runs?area=a2&week=2027-01-04',
    )
    expect(screen.queryByText('Give it to another kitchen')).not.toBeInTheDocument()
  })

  it('closes a case only when every meal has an outcome', async () => {
    const { unmount } = renderAt('/staff/cases/c1')
    expect(await screen.findByText('You can close this case when every meal has an outcome.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Close the case' })).not.toBeInTheDocument()
    unmount()

    answers('/operator/cases/c1', { ...detail, summary: { ...urgent, unsettledMeals: 0 } })
    const sent = recorded('post', '/operator/cases/c1/closing', {})
    renderAt('/staff/cases/c1')
    await userEvent.type(await screen.findByLabelText('Reason'), 'East cooked them')
    answers('/operator/cases', [])
    await userEvent.click(screen.getByRole('button', { name: 'Close the case' }))
    expect(await screen.findByText('There is nothing urgent at the moment.')).toBeInTheDocument()
    expect(sent).toEqual([{ outcome: 'Solved', reason: 'East cooked them' }])
  })
})

describe('complaints and cancellations', () => {
  const complaint: Schemas['MealProblemView'] = {
    id: 'p1',
    customerMealId: 'm1',
    meal: 'Dal with rice',
    description: 'It was cold.',
    photoPresent: true,
    status: 'OPEN',
    refundPercent: null,
    answer: null,
    createdAt: '2027-01-05T12:00:00Z',
  }
  const cancellation: Schemas['OpenCancellation'] = {
    id: 'x1',
    name: 'Carol Example',
    email: 'carol@poshan.test',
    contractNo: 'C-1O3',
    receivedAt: '2027-01-05T12:00:00Z',
  }
  beforeEach(() => {
    allowed('SUPPORT')
    answers('/operator/meal-problems', [complaint])
    answers('/operator/cancellations', [cancellation])
  })

  it('answers a complaint with half of the price', async () => {
    const sent = recorded('post', '/operator/meal-problems/p1/decision', {})
    renderAt('/staff/support')
    const form = within(await screen.findByRole('form', { name: 'Dal with rice' }))
    expect(form.getByRole('link', { name: 'Look at the photo' })).toHaveAttribute(
      'href',
      '/api/v1/operator/meal-problems/p1/photo',
    )
    await userEvent.type(form.getByLabelText('Answer to the customer'), 'We are sorry.')
    // Nobody sends a refund of nothing by accident.
    expect(form.getByRole('button', { name: 'Send the answer' })).toBeDisabled()
    await userEvent.selectOptions(form.getByLabelText('How much of the price goes back?'), 'Half')
    await userEvent.click(form.getByRole('button', { name: 'Send the answer' }))
    await waitFor(() => expect(sent).toEqual([{ refundPercent: 50, answer: 'We are sorry.' }]))
  })

  it('takes any other share', async () => {
    const sent = recorded('post', '/operator/meal-problems/p1/decision', {})
    renderAt('/staff/support')
    const form = within(await screen.findByRole('form', { name: 'Dal with rice' }))
    await userEvent.selectOptions(form.getByLabelText('How much of the price goes back?'), 'Another share')
    await userEvent.type(form.getByLabelText('Percent'), '20')
    await userEvent.type(form.getByLabelText('Answer to the customer'), 'A part.')
    await userEvent.click(form.getByRole('button', { name: 'Send the answer' }))
    await waitFor(() => expect(sent).toEqual([{ refundPercent: 20, answer: 'A part.' }]))
  })

  it('matches a cancellation to the right contract, or refuses it after asking', async () => {
    const sent = recorded('post', '/operator/cancellations/x1/decision', {})
    renderAt('/staff/support')
    const form = within(await screen.findByRole('form', { name: 'Carol Example' }))
    expect(form.getByText('C-1O3')).toBeInTheDocument()
    await userEvent.type(form.getByLabelText('The right contract number'), 'C-103')
    await userEvent.click(form.getByRole('button', { name: 'Cancel this contract' }))
    await waitFor(() => expect(sent).toEqual([{ contractNo: 'C-103' }]))
    await userEvent.click(form.getByRole('button', { name: 'There is no such contract' }))
    expect(sent).toHaveLength(1)
    await userEvent.click(form.getByRole('button', { name: 'Yes, refuse it' }))
    await waitFor(() => expect(sent[1]).toEqual({ contractNo: null }))
  })
})

describe('refunds and open payments', () => {
  beforeEach(() => {
    allowed('FINANCE')
    answers('/operator/refunds', [
      { id: 'f1', market: 'DE', status: 'AWAITING_APPROVAL', amountCents: 6000, reason: 'Cold food', requestedBy: 'u1', createdAt: '2027-01-05T12:00:00Z' },
    ])
    answers('/operator/undecided-payments', [
      { serviceWeekId: 'w1', market: 'IN', week: '2027-01-04', amountCents: 8000, retriesEndAt: '2027-01-02T12:00:00Z' },
    ])
  })

  it('approves a refund and shows why the server refuses one', async () => {
    const sent = recorded('post', '/operator/refunds/f1/decision', {})
    renderAt('/staff/refunds')
    const group = within(await screen.findByRole('group', { name: 'Cold food' }))
    expect(group.getByText('€60.00')).toBeInTheDocument()
    await userEvent.click(group.getByRole('button', { name: 'Approve' }))
    await waitFor(() => expect(sent).toEqual([{ approve: true }]))
    server.use(
      http.post('*/api/v1/operator/refunds/f1/decision', () => problem(403, 'Somebody else has to approve your refund.')),
    )
    await userEvent.click(group.getByRole('button', { name: 'Approve' }))
    expect(await group.findByText('Somebody else has to approve your refund.')).toBeInTheDocument()
  })

  it('gives a payment up only after asking', async () => {
    const sent = recorded('post', '/operator/undecided-payments/w1/give-up', {})
    renderAt('/staff/refunds')
    await userEvent.click(await screen.findByRole('button', { name: 'Give up this payment' }))
    // A customer in India, next to a refund in Germany.
    expect(screen.getByText('₹80.00')).toBeInTheDocument()
    expect(screen.getByText('€60.00')).toBeInTheDocument()
    expect(sent).toHaveLength(0)
    await userEvent.click(screen.getByRole('button', { name: 'Yes, cancel the week' }))
    await waitFor(() => expect(sent).toHaveLength(1))
  })
})

describe('partner pay', () => {
  const statement: Schemas['StatementView'] = {
    id: 's1',
    organisationId: 'o1',
    organisation: 'West Kitchen',
    market: 'DE',
    month: '2026-12-01',
    status: 'DRAFT',
    totalCents: 40000,
    lines: [{ kind: 'PORTION_COOKED', description: 'Dal with rice', quantity: 100, unitCents: 400, totalCents: 40000 }],
    payable: true,
    paidOn: null,
    bankReference: null,
  }
  const line: Schemas['EarningView'] = {
    id: 'e1',
    organisationId: 'o1',
    organisation: 'West Kitchen',
    market: 'DE',
    kind: 'DEDUCTION',
    day: '2026-12-10',
    description: 'Lost cooling box',
    amountCents: -2000,
    status: 'DISPUTED',
    dispute: 'We gave it back',
    answer: null,
    statementId: null,
  }
  beforeEach(() => {
    allowed('FINANCE')
    answers('/operator/statements', [statement])
    answers('/operator/disputed-earnings', [line])
    answers('/operator/organisations', [{ id: 'o1', market: 'DE', type: 'KITCHEN', name: 'West Kitchen' }])
  })

  it('approves a statement first and records the transfer afterwards', async () => {
    const approved = recorded('post', '/operator/statements/s1/approval', {})
    renderAt('/staff/pay')
    const group = await screen.findByRole('group', { name: 'West Kitchen, December 2026' })
    expect(within(group).queryByRole('button', { name: 'Record the payment' })).not.toBeInTheDocument()
    answers('/operator/statements', [{ ...statement, status: 'APPROVED' }])
    await userEvent.click(within(group).getByRole('button', { name: 'Approve' }))
    const paid = recorded('post', '/operator/statements/s1/payment', {})
    await userEvent.type(await screen.findByLabelText('Reference of the transfer'), 'TX-1')
    const day = screen.getByLabelText('Paid on')
    await userEvent.clear(day)
    await userEvent.type(day, '2026-12-20')
    await userEvent.click(screen.getByRole('button', { name: 'Record the payment' }))
    await waitFor(() => expect(paid).toEqual([{ paidOn: '2026-12-20', bankReference: 'TX-1' }]))
    expect(approved).toHaveLength(1)
  })

  it('holds the pay of a partner without bank details', async () => {
    answers('/operator/statements', [{ ...statement, status: 'APPROVED', payable: false }])
    renderAt('/staff/pay')
    expect(await screen.findByText(/no approved bank details/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Record the payment' })).not.toBeInTheDocument()
  })

  it('decides a disputed deduction without asking for a minus sign', async () => {
    const sent = recorded('post', '/operator/disputed-earnings/e1/decision', {})
    renderAt('/staff/pay')
    const form = within(await screen.findByRole('form', { name: 'Lost cooling box' }))
    expect(form.getByText('We gave it back')).toBeInTheDocument()
    const amount = form.getByLabelText('Amount to take off in EUR')
    await userEvent.clear(amount)
    await userEvent.type(amount, '8.95')
    await userEvent.type(form.getByLabelText('Answer'), 'Half of it')
    await userEvent.click(form.getByRole('button', { name: 'Decide' }))
    await waitFor(() => expect(sent).toEqual([{ amountCents: -895, answer: 'Half of it' }]))
    await userEvent.clear(amount)
    await userEvent.type(amount, '0')
    await userEvent.click(form.getByRole('button', { name: 'Decide' }))
    await waitFor(() => expect(sent[1]).toEqual({ amountCents: 0, answer: 'Half of it' }))
  })

  it('shows the work of one partner and takes something off', async () => {
    const asked = searches('/operator/organisations/o1/earnings', [{ ...line, id: 'e2', status: 'OPEN', dispute: null, kind: 'PORTION_COOKED', description: 'Oats', amountCents: 400 }])
    const sent = recorded('post', '/operator/organisations/o1/deductions', {})
    renderAt('/staff/pay')
    await userEvent.selectOptions(await screen.findByLabelText('Partner'), 'West Kitchen')
    expect(await screen.findByText('Oats')).toBeInTheDocument()
    expect(asked[0]?.get('month')).toMatch(/^\d{4}-\d{2}$/)
    const form = within(screen.getByRole('form', { name: 'Take something off' }))
    await userEvent.type(form.getByLabelText('Amount to take off in EUR'), '20')
    await userEvent.type(form.getByLabelText('Reason'), 'Broken box')
    await userEvent.click(form.getByRole('button', { name: 'Take it off' }))
    await waitFor(() => expect(sent).toEqual([expect.objectContaining({ amountCents: 2000, reason: 'Broken box' })]))
  })
})

describe('recalls', () => {
  const meal: Schemas['TracedMeal'] = {
    boxCode: 'B-7',
    name: 'Dal with rice',
    serviceDate: '2027-01-05',
    kitchen: 'West',
    status: 'DELIVERED',
    customer: 'Carol Example',
    email: 'carol@poshan.test',
    phone: null,
    lots: [{ ingredientId: 'i1', ingredient: 'Red lentils', supplier: 'Farm shop', lotNo: 'L-1' }],
    lotsNotRecorded: ['Rice'],
  }
  beforeEach(() => {
    allowed('RECALL')
    answers('/ingredients', [{ id: 'i1', name: 'Red lentils' }])
  })

  it('follows a lot to the customers and recalls it after a reason and a second click', async () => {
    const asked = searches('/operator/trace/lots', { recalled: false, meals: [meal], gaps: ['Dal, 4 January, West'] })
    const sent = recorded('post', '/operator/recalls', { recalled: true, meals: [meal], gaps: [] })
    renderAt('/staff/recall')
    await userEvent.type(await screen.findByLabelText('Ingredient'), 'lent')
    await userEvent.click(await screen.findByRole('radio', { name: 'Red lentils' }))
    await userEvent.type(screen.getByLabelText('Lot number'), 'L-1')
    await userEvent.click(screen.getByRole('button', { name: 'Find the meals' }))
    expect(await screen.findByText('carol@poshan.test')).toBeInTheDocument()
    expect(screen.getByText('Dal, 4 January, West')).toBeInTheDocument()
    expect(asked.map(String)).toEqual(['ingredientId=i1&lotNo=L-1'])

    expect(screen.getByRole('button', { name: 'Recall' })).toBeDisabled()
    await userEvent.type(screen.getByLabelText('Reason, as customers will read it'), 'Glass in it')
    await userEvent.click(screen.getByRole('button', { name: 'Recall' }))
    expect(sent).toHaveLength(0)
    await userEvent.click(screen.getByRole('button', { name: 'Yes, recall this lot' }))
    expect(await screen.findByText(/This lot has been recalled/)).toBeInTheDocument()
    expect(sent).toEqual([{ ingredientId: 'i1', lotNo: 'L-1', reason: 'Glass in it' }])
    expect(screen.queryByRole('button', { name: 'Recall' })).not.toBeInTheDocument()
  })

  it('goes from a box to the lots in it', async () => {
    answers('/operator/trace/boxes/B-7', [meal])
    const asked = searches('/operator/trace/lots', { recalled: false, meals: [], gaps: [] })
    renderAt('/staff/recall')
    await userEvent.type(await screen.findByLabelText('Code of the box'), 'B-7')
    await userEvent.click(screen.getByRole('button', { name: 'Find the box' }))
    expect(await screen.findByText('No lot written down: Rice')).toBeInTheDocument()
    expect(asked).toHaveLength(0)
    await userEvent.click(screen.getByRole('button', { name: 'Follow Red lentils, lot L-1' }))
    expect(await screen.findByText('No packed meal contains it.')).toBeInTheDocument()
    expect(asked).toHaveLength(1)
  })
})

describe('audit log', () => {
  const entry: Schemas['AuditSearchView'] = {
    id: 'a1',
    occurredAt: '2027-01-05T12:00:00Z',
    action: 'REFUND_DECIDED',
    actorUserId: 'u1',
    actor: 'Olga Operator',
    organisationId: null,
    targetType: 'refund',
    targetId: 'f1',
    details: { approved: 'true' },
  }
  beforeEach(() => allowed('AUDIT'))

  it('searches whole days as the reader counts them and understands the words it shows', async () => {
    const asked = searches('/operator/audit', [entry, { ...entry, id: 'a2', actorUserId: null, actor: null }])
    renderAt('/staff/audit')
    const from = await screen.findByLabelText('From')
    await userEvent.clear(from)
    await userEvent.type(from, '2027-01-05')
    const to = screen.getByLabelText('Until and including')
    await userEvent.clear(to)
    await userEvent.type(to, '2027-01-05')
    await userEvent.type(screen.getByLabelText('Action'), 'Refund decided')
    expect(asked).toHaveLength(0)
    await userEvent.click(screen.getByRole('button', { name: 'Search' }))
    expect(await screen.findAllByText('Refund decided')).toHaveLength(2)
    expect(screen.getByText('The system')).toBeInTheDocument()
    expect(Object.fromEntries(asked[0] ?? [])).toEqual({
      from: '2027-01-04T15:00:00.000Z',
      to: '2027-01-05T15:00:00.000Z',
      action: 'REFUND_DECIDED',
    })
  })

  it('needs a purpose to look at one person', async () => {
    const asked = searches('/operator/audit', [entry])
    renderAt('/staff/audit')
    await userEvent.click(await screen.findByRole('button', { name: 'Search' }))
    await userEvent.click(await screen.findByRole('button', { name: 'Olga Operator' }))
    expect(screen.getByText('Only what Olga Operator did')).toBeInTheDocument()
    expect(screen.getByLabelText('Why do you search?')).toBeRequired()
    await userEvent.type(screen.getByLabelText('Why do you search?'), 'A complaint')
    await userEvent.click(screen.getByRole('button', { name: 'Search' }))
    await waitFor(() => expect(asked).toHaveLength(2))
    expect(asked[1]?.get('actorUserId')).toBe('u1')
    expect(asked[1]?.get('purpose')).toBe('A complaint')
  })
})

describe('daily figures', () => {
  const none = { confirmed: 0, waiting: 0, accepted: 0, packed: 0, onTheWay: 0, delivered: 0, failed: 0, cancelled: 0 }
  const figures: Schemas['MealFigures'][] = [
    { ...none, day: '2027-01-04', kitchenId: 'k1', kitchen: 'West', confirmed: 3, delivered: 2, failed: 1 },
    { ...none, day: '2027-01-04', kitchenId: null, kitchen: null, confirmed: 1, cancelled: 1 },
    { ...none, day: '2027-01-05', kitchenId: 'k1', kitchen: 'West', confirmed: 2, packed: 2 },
  ]
  const record: Schemas['MealRecordView'] = {
    id: 'm1',
    name: 'Dal with rice',
    category: 'LUNCH',
    window: 'MIDDAY',
    kitchenId: 'k1',
    kitchen: 'West',
    status: 'DELIVERED',
    reason: null,
  }
  beforeEach(() => {
    allowed('OPERATIONS')
    answers('/organisations/areas', [{ id: 'a1', market: 'DE', name: 'Stuttgart' }])
    answers('/operator/areas/a1/figures', figures)
    answers('/operator/areas/a1/figures/2027-01-04/meals', [
      record,
      { ...record, id: 'm2' },
      { ...record, id: 'm3', name: 'Oats', status: 'FAILED', reason: 'CUSTOMER_ABSENT' },
      { ...record, id: 'm4', name: 'Stew', status: 'CANCELLED', reason: 'NO_KITCHEN', kitchenId: null, kitchen: null },
    ])
  })
  const path = '/staff/figures?area=a1&week=2027-01-04'

  it('adds the kitchens of a day and gives the share when the day is over', async () => {
    renderAt(path)
    const monday = await screen.findByRole('row', { name: /^Monday 4 January/ })
    expect(within(monday).getAllByRole('cell').map((cell) => cell.textContent)).toEqual([
      '4', '0', '0', '0', '0', '2', '1', '1', '50 %',
    ])
    expect(within(screen.getByRole('row', { name: /^Tuesday 5 January/ })).getByText('–')).toBeInTheDocument()
    expect(within(screen.getByRole('row', { name: /^Whole week/ })).getAllByRole('cell')[0]).toHaveTextContent('6')
  })

  it('shows as many meals as the number says', async () => {
    renderAt(path)
    await userEvent.click(await screen.findByRole('button', { name: 'Monday 4 January: Failed: 1' }))
    const failed = within(await screen.findByRole('region', { name: 'Monday 4 January: Failed' }))
    expect(await failed.findByText('Nobody was there')).toBeInTheDocument()
    expect(failed.getAllByRole('listitem')).toHaveLength(1)
    await userEvent.click(screen.getByRole('button', { name: 'Monday 4 January: Paid: 4' }))
    const all = within(await screen.findByRole('region', { name: 'Monday 4 January: Paid' }))
    expect(await all.findAllByRole('listitem')).toHaveLength(4)
    await userEvent.selectOptions(screen.getByLabelText('Kitchen'), 'West')
    expect(all.getAllByRole('listitem')).toHaveLength(3)
    expect(screen.getByRole('button', { name: 'Monday 4 January: Paid: 3' })).toBeInTheDocument()
  })

  it('offers what is shown as a table', async () => {
    renderAt(path)
    await userEvent.selectOptions(await screen.findByLabelText('Kitchen'), 'No kitchen')
    const link = screen.getByRole('link', { name: 'Download as a table' })
    const rows = decodeURIComponent(link.getAttribute('href') ?? '').split('\r\n')
    expect(rows).toHaveLength(2)
    expect(rows[1]).toBe('"2027-01-04","No kitchen","1","0","0","0","0","0","0","1"')
  })
})
