import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { answers } from '@/test/customer'
import { batch } from '@/test/kitchen'
import { alice, commercialService, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'
import { kitchen, kitchenView, recorded, worksFor } from '@/test/work'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

const cook = { ...kitchen, mayAcceptWork: true }

beforeEach(() => {
  localStorage.clear()
  sessionStorage.clear()
  commercialService(true)
  signedInAs(alice)
  answers('/me/permissions', [])
  worksFor(cook)
})

describe('proposals', () => {
  const proposal = batch({ status: 'PROPOSED', respondBy: '2027-01-01T11:00:00Z' })
  beforeEach(() => answers('/kitchens/k1/proposals', [proposal]))

  it('shows what is asked, for how much money and until when', async () => {
    renderAt('/work/o1/proposals')
    const card = await screen.findByRole('group', { name: 'Dal with rice' })
    expect(within(card).getByText('€4.00')).toBeInTheDocument()
    expect(within(card).getByText('€40.00')).toBeInTheDocument()
    expect(within(card).getByText('Milk')).toBeInTheDocument()
    expect(within(card).getByText(/Friday,? 1 January at 12:00/)).toBeInTheDocument()
  })

  it('accepts all of it, or only a part', async () => {
    const sent = recorded('post', '/kitchens/k1/batches/b1/acceptance', batch())
    renderAt('/work/o1/proposals')
    await userEvent.click(await screen.findByRole('button', { name: 'Accept 10 portions' }))
    await waitFor(() => expect(sent).toEqual([{ portions: 10 }]))

    const portions = screen.getByLabelText('Portions you can cook')
    await userEvent.clear(portions)
    await userEvent.type(portions, '6')
    await userEvent.click(screen.getByRole('button', { name: 'Accept 6 portions' }))
    await waitFor(() => expect(sent).toHaveLength(2))
    expect(sent[1]).toEqual({ portions: 6 })
  })

  it('refuses only with a reason', async () => {
    const sent = recorded('post', '/kitchens/k1/batches/b1/rejection')
    renderAt('/work/o1/proposals')
    const refuse = await screen.findByRole('button', { name: 'Refuse' })
    expect(refuse).toBeDisabled()
    await userEvent.type(screen.getByLabelText('Reason, if you refuse'), 'Oven is broken')
    await userEvent.click(refuse)
    await waitFor(() => expect(sent).toEqual([{ reason: 'Oven is broken' }]))
  })

  it('tells a colleague who may not answer', async () => {
    worksFor(kitchen)
    renderAt('/work/o1/proposals')
    expect(await screen.findByText('The owner has not allowed you to answer proposals.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Accept/ })).not.toBeInTheDocument()
  })
})

describe('the cooking week', () => {
  it('lists the work by production day, for the kitchen that was chosen last', async () => {
    answers('/organisations/o1/kitchens', [kitchenView, { ...kitchenView, id: 'k2', name: 'East' }])
    const asked: string[] = []
    server.use(
      http.get('*/api/v1/kitchens/:kitchen/schedule', ({ request, params }) => {
        const query = new URL(request.url).searchParams
        asked.push(`${String(params.kitchen)} ${query.get('from')} ${query.get('to')}`)
        return Response.json([batch(), batch({ id: 'b2', name: 'Oats', productionDate: '2027-01-06', serviceDate: '2027-01-07', held: true })])
      }),
    )
    const first = renderAt('/work/o1/cooking?day=2027-01-04')
    const monday = await screen.findByRole('region', { name: 'Monday 4 January' })
    expect(within(monday).getByRole('link', { name: 'Dal with rice' })).toHaveAttribute(
      'href',
      '/work/o1/cooking/2027-01-04/b1',
    )
    expect(within(screen.getByRole('region', { name: 'Wednesday 6 January' })).getByText('Stopped')).toBeInTheDocument()
    await userEvent.selectOptions(screen.getByLabelText('Kitchen'), 'East')
    await waitFor(() => expect(asked).toEqual(['k1 2027-01-04 2027-01-10', 'k2 2027-01-04 2027-01-10']))
    await userEvent.click(screen.getByRole('button', { name: 'Next week' }))
    await waitFor(() => expect(asked.at(-1)).toBe('k2 2027-01-11 2027-01-17'))

    first.unmount()
    renderAt('/work/o1/cooking?day=2027-01-04')
    await waitFor(() => expect(asked.at(-1)).toBe('k2 2027-01-04 2027-01-10'))
  })

  it('adds everything up in one shopping list', async () => {
    answers('/kitchens/k1/shopping-list', [{ ingredientId: 'i1', name: 'Lentils', grams: 1000, gramsWithWaste: 1050 }])
    renderAt('/work/o1/shopping?day=2027-01-04')
    expect(await screen.findByRole('row', { name: 'Lentils 1.05 kg' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Print' })).toBeInTheDocument()
  })
})

describe('one meal to cook', () => {
  const path = '/work/o1/cooking/2027-01-04/b1'

  it('starts, and does not cook without the hygiene confirmation', async () => {
    answers('/kitchens/k1/schedule', [batch()])
    const started = recorded('post', '/kitchens/k1/batches/b1/start', batch({ status: 'IN_PREPARATION' }))
    const page = renderAt(path)
    expect(await screen.findByRole('heading', { level: 1, name: 'Dal with rice' })).toBeInTheDocument()
    expect(screen.getByText('Wash the lentils.')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Start cooking' }))
    await waitFor(() => expect(started).toHaveLength(1))

    page.unmount()
    worksFor({ ...cook, hygieneConfirmed: false })
    renderAt(path)
    expect(await screen.findByText('Please confirm your hygiene instruction first.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Start cooking' })).not.toBeInTheDocument()
  })

  it('records the lot of every ingredient', async () => {
    answers('/kitchens/k1/schedule', [
      batch({ status: 'IN_PREPARATION', lots: [{ ingredientId: 'i2', supplier: 'Mill', lotNo: 'R-7' }] }),
    ])
    const sent = recorded('post', '/kitchens/k1/batches/b1/lots', batch())
    renderAt(path)
    expect(await screen.findByText('1 of 2 ingredients have a lot')).toBeInTheDocument()
    expect(screen.getByText('R-7 (Mill)')).toBeInTheDocument()

    expect(screen.getByLabelText('Ingredient')).toHaveValue('i1')
    await userEvent.type(screen.getByLabelText('Supplier'), 'Farm')
    await userEvent.type(screen.getByLabelText('Lot number'), 'L-1')
    await userEvent.click(screen.getByRole('button', { name: 'Record lot' }))
    await waitFor(() => expect(sent).toEqual([{ ingredientId: 'i1', supplier: 'Farm', lotNo: 'L-1' }]))
  })

  it('records temperatures and says when they are not safe', async () => {
    answers('/kitchens/k1/schedule', [
      batch({
        status: 'IN_PREPARATION',
        coreCelsius: 60,
        chilledCelsius: 4,
        temperatureProblem: 'It has to reach 75 °C.',
      }),
    ])
    const sent = recorded('post', '/kitchens/k1/batches/b1/temperatures', batch())
    renderAt(path)
    expect(await screen.findByRole('alert')).toHaveTextContent('It has to reach 75 °C.')
    await userEvent.type(screen.getByLabelText('Hottest point in °C'), '78.5')
    await userEvent.type(screen.getByLabelText('After cooling in °C'), '4')
    await userEvent.click(screen.getByRole('button', { name: 'Record temperatures' }))
    await waitFor(() => expect(sent).toEqual([{ coreCelsius: 78.5, chilledCelsius: 4 }]))
  })

  it('shows a change until somebody has seen it', async () => {
    answers('/kitchens/k1/schedule', [batch({ changeNote: '2 portions were cancelled.' })])
    const sent = recorded('post', '/kitchens/k1/batches/b1/change-seen', batch())
    renderAt(path)
    expect(await screen.findByText('2 portions were cancelled.')).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'I have seen this' }))
    await waitFor(() => expect(sent).toHaveLength(1))
  })

  it('reports a problem and suggests another ingredient', async () => {
    answers('/kitchens/k1/schedule', [batch({ status: 'IN_PREPARATION' })])
    answers('/ingredients', [{ id: 'i9', name: 'Mung beans' }])
    const sent = recorded('post', '/kitchens/k1/batches/b1/problem', batch({ held: true }))
    renderAt(path)
    await userEvent.click(await screen.findByRole('button', { name: 'Report a problem' }))
    const form = screen.getByRole('form', { name: 'Report a problem' })
    await userEvent.selectOptions(within(form).getByLabelText('What is wrong?'), 'An ingredient is missing')
    const portions = within(form).getByLabelText('Portions at risk')
    expect(portions).toHaveValue(10)
    await userEvent.clear(portions)
    await userEvent.type(portions, '4')
    await userEvent.type(within(form).getByLabelText('What happened?'), 'Too few lentils')
    await userEvent.selectOptions(within(form).getByLabelText('Missing ingredient'), 'Lentils')
    await userEvent.type(within(form).getByLabelText('Search a replacement'), 'mung')
    await userEvent.click(await within(form).findByRole('radio', { name: 'Mung beans' }))
    await userEvent.click(within(form).getByRole('button', { name: 'Send' }))

    await waitFor(() => expect(sent).toHaveLength(1))
    for (const part of ['INGREDIENT', '4', 'Too few lentils', 'i1', 'i9']) {
      expect(sent[0]).toContain(part)
    }
  })

  it('stops the work while the platform looks into it', async () => {
    answers('/kitchens/k1/schedule', [batch({ status: 'IN_PREPARATION', held: true })])
    renderAt(path)
    expect(await screen.findByText(/Stop\. The platform is looking into this work/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Record temperatures' })).not.toBeInTheDocument()
  })

  it('repeats what the server refused', async () => {
    answers('/kitchens/k1/schedule', [batch()])
    server.use(http.post('*/batches/b1/start', () => problem(409, 'This is cooked on 2027-01-04.')))
    renderAt(path)
    await userEvent.click(await screen.findByRole('button', { name: 'Start cooking' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('This is cooked on 2027-01-04.')
  })
})
