import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Schemas } from '@/services/api/contract'
import { answers } from '@/test/customer'
import { alice, commercialService, renderAt, signedInAs } from '@/test/render'
import { recorded } from '@/test/work'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

const areas: Schemas['AreaView'][] = ['Stuttgart', 'Munich'].map((name, index) => ({
  id: `a${index + 1}`,
  name,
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
