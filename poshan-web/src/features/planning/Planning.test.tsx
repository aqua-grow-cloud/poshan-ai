import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Schemas } from '@/services/api/contract'
import { answers } from '@/test/customer'
import { withoutAddress } from '@/test/delivery'
import { alice, commercialService, renderAt, signedInAs } from '@/test/render'
import { recorded } from '@/test/work'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

const areas: Schemas['AreaView'][] = ['Stuttgart', 'Munich'].map((name, index) => ({
  id: `a${index + 1}`,
  name,
  market: 'DE',
  timeZone: 'Europe/Berlin',
  status: 'OPEN',
  postcodes: [],
}))

beforeEach(() => {
  localStorage.clear()
  sessionStorage.clear()
  commercialService(true)
  signedInAs(alice)
  answers('/me/permissions', ['OPERATIONS'])
  answers('/organisations/areas', areas)
})

describe('assigning meals', () => {
  const planned: Schemas['OperatorBatchView'] = {
    id: 'b1',
    kitchenId: 'k1',
    kitchen: 'West',
    name: 'Dal with rice',
    category: 'LUNCH',
    serviceDate: '2027-01-05',
    productionDate: '2027-01-04',
    portions: 10,
    status: 'PLANNED',
    why: 'Most free capacity',
    reason: null,
    respondBy: null,
    held: false,
  }
  const overview: Schemas['AllocationView'] = {
    confirmedPortions: 30,
    allocatedPortions: 22,
    openPortions: 8,
    decideBy: '2027-01-02T11:00:00Z',
    batches: [
      planned,
      { ...planned, id: 'b2', name: 'Oats', status: 'REJECTED', reason: 'Oven is broken' },
      { ...planned, id: 'b3', name: 'Stew', status: 'ACCEPTED' },
    ],
  }
  const path = '/staff/cooking?area=a1&week=2027-01-04'
  beforeEach(() => answers('/operator/areas/a1/allocation/2027-01-04', overview))

  it('shows how much of the week has a kitchen', async () => {
    renderAt(path)
    const numbers = await screen.findByRole('region', { name: 'This week' })
    expect(within(numbers).getByText('22 of 30')).toBeInTheDocument()
    expect(within(numbers).getByText('8')).toBeInTheDocument()
    expect(screen.getByText('Oven is broken')).toBeInTheDocument()
    expect(screen.getAllByRole('button', { name: /^Move/ })).toHaveLength(1)
  })

  it('shows the times of the area, and begins with its next week', async () => {
    answers('/organisations/areas', [{ ...areas[0], id: 'a9', name: 'Hyderabad', market: 'IN' }])
    // Sunday evening in Europe, already Monday in India.
    vi.useFakeTimers({ now: new Date('2027-01-10T20:00:00Z'), toFake: ['Date'] })
    answers('/operator/areas/a9/allocation/2027-01-18', overview)
    renderAt('/staff/cooking')
    const numbers = await screen.findByRole('region', { name: 'This week' })
    expect(within(numbers).getByText('Saturday 2 January at 16:30')).toBeInTheDocument()
    vi.useRealTimers()
  })

  it('sends the plan to the kitchens', async () => {
    const sent = recorded('post', '/operator/areas/a1/allocation/2027-01-04/confirmation', overview)
    renderAt(path)
    await userEvent.click(await screen.findByRole('button', { name: 'Ask the kitchens (1)' }))
    await waitFor(() => expect(sent).toHaveLength(1))
  })

  it('moves work to a kitchen that can take it, with a reason', async () => {
    answers('/operator/batches/b1/kitchens', [
      { kitchenId: 'k1', name: 'West', freePortions: 90, brokenRules: [] },
      { kitchenId: 'k2', name: 'East', freePortions: 40, brokenRules: [] },
      { kitchenId: 'k3', name: 'South', freePortions: 0, brokenRules: ['It is closed that day'] },
    ])
    const sent = recorded('post', '/operator/batches/b1/move', overview)
    renderAt(path)
    await userEvent.click(await screen.findByRole('button', { name: 'Move Dal with rice' }))
    expect(await screen.findByRole('radio', { name: /South/ })).toBeDisabled()
    expect(screen.getByText(/It is closed that day/)).toBeInTheDocument()
    expect(screen.queryByRole('radio', { name: /West/ })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('radio', { name: /East/ }))
    const portions = screen.getByLabelText('Portions')
    await userEvent.clear(portions)
    await userEvent.type(portions, '4')
    await userEvent.type(screen.getByLabelText('Reason'), 'West is nearly full')
    await userEvent.click(screen.getByRole('button', { name: 'Move the work' }))
    await waitFor(() => expect(sent).toEqual([{ kitchenId: 'k2', portions: 4, reason: 'West is nearly full' }]))
  })

  it('changes the area and the week', async () => {
    answers('/operator/areas/a2/allocation/2027-01-04', { ...overview, batches: [] })
    answers('/operator/areas/a2/allocation/2027-01-11', { ...overview, openPortions: 3, batches: [] })
    renderAt(path)
    await userEvent.selectOptions(await screen.findByLabelText('Area'), 'Munich')
    expect(await screen.findByText('No work for kitchens in this week.')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Next week' }))
    expect(await screen.findByText('Week of Monday 11 January')).toBeInTheDocument()
    expect(within(await screen.findByRole('region', { name: 'This week' })).getByText('3')).toBeInTheDocument()
  })
})

describe('planning runs', () => {
  const planned: Schemas['OperatorRunView'] = {
    id: 'r1',
    code: 'RUN777',
    status: 'SUGGESTED',
    kitchen: 'West',
    serviceDate: '2027-01-05',
    window: 'MIDDAY',
    pickupAt: '2027-01-05T09:00:00Z',
    minutes: 20,
    tooLong: false,
    courier: null,
    driver: null,
    assignNote: null,
    note: null,
    stops: [withoutAddress(), withoutAddress({ id: 's2', stopNo: 2, boxCode: 'BOXBBB33' })],
    offers: [],
  }
  const searching: Schemas['OperatorRunView'] = {
    ...planned,
    status: 'SEARCHING',
    offers: [
      { courier: 'Bikes', status: 'REJECTED', sentAt: '2027-01-02T11:00:00Z', respondBy: '2027-01-02T12:00:00Z', answer: 'No time' },
    ],
  }
  const path = '/staff/runs?area=a1&week=2027-01-04'
  const given = (...runs: Schemas['OperatorRunView'][]) => answers('/operator/areas/a1/runs/2027-01-04', runs)

  it('confirms a run, but not one that is too long', async () => {
    given(planned, { ...planned, id: 'r2', code: 'RUN888', tooLong: true })
    const sent = recorded('post', '/operator/runs/r1/confirmation', planned)
    renderAt(path)
    const long = await screen.findByRole('group', { name: 'Run RUN888' })
    expect(within(long).getByText(/too long/)).toBeInTheDocument()
    expect(within(long).getByRole('button', { name: 'Look for a driver' })).toBeDisabled()
    await userEvent.click(
      within(screen.getByRole('group', { name: 'Run RUN777' })).getByRole('button', { name: 'Look for a driver' }),
    )
    await waitFor(() => expect(sent).toHaveLength(1))
  })

  it('moves a box to a run that fits, or to a new one', async () => {
    given(planned, { ...planned, id: 'r2', code: 'RUN888', stops: [] }, { ...planned, id: 'r3', code: 'RUN999', window: 'MORNING' })
    const sent = recorded('post', '/operator/boxes/BOXBBB33/move', planned)
    renderAt(path)
    const card = await screen.findByRole('group', { name: 'Run RUN777' })
    const target = within(card).getByLabelText('Move BOXBBB33')
    expect(within(target).queryByRole('option', { name: /RUN999/ })).not.toBeInTheDocument()
    await userEvent.selectOptions(target, 'To run RUN888')
    await waitFor(() => expect(sent).toEqual([{ runId: 'r2' }]))
    await userEvent.selectOptions(target, 'To a new run')
    await waitFor(() => expect(sent).toHaveLength(2))
    expect(sent[1]).toEqual({ runId: null })
  })

  it('offers a run to several companies, or assigns it after a phone call', async () => {
    given(searching)
    answers('/operator/runs/r1/couriers', [
      { organisationId: 'o1', name: 'Bikes', worksThen: true, obstacles: [] },
      { organisationId: 'o2', name: 'Vans', worksThen: false, obstacles: [] },
      { organisationId: 'o3', name: 'Trikes', worksThen: true, obstacles: ['has no agreed rate'] },
    ])
    const offered = recorded('post', '/operator/runs/r1/offers', searching)
    const assigned = recorded('post', '/operator/runs/r1/assignment', searching)
    renderAt(path)
    expect(await screen.findByText(/No time/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Choose a company' }))
    expect(await screen.findByRole('checkbox', { name: /Trikes/ })).toBeDisabled()
    expect(screen.getByText(/has no agreed rate/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('checkbox', { name: /Bikes/ }))
    await userEvent.click(screen.getByRole('checkbox', { name: /Vans/ }))
    const assign = screen.getByRole('button', { name: 'Assign without asking' })
    expect(assign).toBeDisabled()
    await userEvent.click(screen.getByRole('button', { name: 'Ask these companies' }))
    await waitFor(() => expect(offered).toEqual([{ courierIds: ['o1', 'o2'] }]))

    await userEvent.click(await screen.findByRole('button', { name: 'Choose a company' }))
    await userEvent.click(await screen.findByRole('checkbox', { name: /Vans/ }))
    await userEvent.type(screen.getByLabelText('Who agreed, and when?'), 'Mia said yes at 9:00')
    await userEvent.click(screen.getByRole('button', { name: 'Assign without asking' }))
    await waitFor(() =>
      expect(assigned).toEqual([{ courierId: 'o2', driverId: null, note: 'Mia said yes at 9:00' }]),
    )
  })

  it('takes a run back with a reason, and opens the photo of a delivery', async () => {
    given({
      ...planned,
      status: 'ACCEPTED',
      courier: 'Bikes',
      driver: 'Dave',
      stops: [withoutAddress({ status: 'DELIVERED', proof: 'PHOTO', finishedAt: '2027-01-05T10:10:00Z' })],
    })
    const sent = recorded('post', '/operator/runs/r1/take-back', planned)
    renderAt(path)
    expect(await screen.findByRole('link', { name: 'Photo' })).toHaveAttribute('href', '/api/v1/operator/deliveries/s1/photo')
    await userEvent.type(screen.getByLabelText('Reason for taking it back'), 'Driver is ill')
    await userEvent.click(screen.getByRole('button', { name: 'Take the run back' }))
    await waitFor(() => expect(sent).toEqual([{ reason: 'Driver is ill' }]))
  })
})
