import 'fake-indexeddb/auto'
import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { answers } from '@/test/customer'
import { home, run, stop, withoutAddress } from '@/test/delivery'
import { alice, commercialService, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'
import { courier, recorded, worksFor } from '@/test/work'
import { forget, waiting } from './proofQueue'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

beforeEach(async () => {
  localStorage.clear()
  sessionStorage.clear()
  for (const { stopId } of await waiting(alice.loginId)) {
    await forget(alice.loginId, stopId)
  }
  commercialService(true)
  signedInAs(alice)
  answers('/me/permissions', [])
  worksFor(courier)
})

const onTheWay = run({
  status: 'EN_ROUTE',
  stops: [
    stop({ status: 'EN_ROUTE', expectedAt: '2027-01-05T10:10:00Z' }),
    stop({ id: 's2', stopNo: 2, boxCode: 'BOXBBB33', postcode: '70174', status: 'EN_ROUTE', address: { ...home, lines: ['Königstraße 7', '70174 Stuttgart'] } }),
  ],
})

describe('offers', () => {
  beforeEach(() =>
    answers('/organisations/o2/delivery-offers', [
      {
        id: 'f1',
        kitchen: 'West',
        kitchenAddress: 'Herdweg 1, 70173 Stuttgart',
        postcodes: ['70173', '70174'],
        boxes: 2,
        pickupAt: '2027-01-05T09:00:00Z',
        windowFrom: '2027-01-05T10:00:00Z',
        windowTo: '2027-01-05T12:00:00Z',
        payPerBoxCents: 350,
        payTotalCents: 700,
        respondBy: '2027-01-02T12:00:00Z',
      },
    ]),
  )

  it('shows everything that matters before saying yes, and names the driver', async () => {
    const sent = recorded('post', '/organisations/o2/delivery-offers/f1/acceptance', run())
    answers('/organisations/o2/runs', [run()])
    renderAt('/work/o2/offers')
    const card = await screen.findByRole('group', { name: 'West' })
    expect(within(card).getByText('€7.00 (€3.50 per box)')).toBeInTheDocument()
    expect(within(card).getByText('70173, 70174')).toBeInTheDocument()
    await userEvent.selectOptions(await within(card).findByLabelText('Who drives?'), 'Bob Example')
    await userEvent.click(within(card).getByRole('button', { name: 'Accept' }))
    await waitFor(() => expect(sent).toEqual([{ driverId: 'u2' }]))
  })

  it('refuses without needing a reason', async () => {
    const sent = recorded('post', '/organisations/o2/delivery-offers/f1/rejection')
    renderAt('/work/o2/offers')
    await userEvent.click(await screen.findByRole('button', { name: 'Refuse' }))
    await waitFor(() => expect(sent).toEqual([{ reason: null }]))
  })
})

describe('picking up', () => {
  it('shows the code for the kitchen, scans the boxes and confirms them', async () => {
    answers('/organisations/o2/runs', [
      run({ stops: [stop({ scannedByKitchen: true, scannedByDriver: true }), stop({ id: 's2', boxCode: 'BOXBBB33' })] }),
    ])
    const scanned = recorded('post', '/organisations/o2/runs/r1/boxes', run())
    const confirmed = recorded('post', '/organisations/o2/runs/r1/receipt', run())
    renderAt('/work/o2/runs/r1')
    expect(await screen.findByRole('img', { name: 'Code RUN777' })).toBeInTheDocument()
    expect(screen.getByText('You have 1 of 2 boxes')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Scan or type a box'), 'boxbbb33{Enter}')
    await waitFor(() => expect(scanned).toEqual([{ boxCode: 'BOXBBB33' }]))

    await userEvent.type(screen.getByLabelText('How many boxes did you count?'), '2')
    const confirm = screen.getByRole('button', { name: 'I have the boxes' })
    expect(confirm).toBeDisabled()
    await userEvent.click(screen.getByLabelText('All boxes are closed, dry and cold.'))
    await userEvent.click(confirm)
    await waitFor(() => expect(confirmed).toEqual([{ boxes: 2, goodCondition: true }]))
  })

  it('starts the run once the boxes were handed over', async () => {
    answers('/organisations/o2/runs', [run({ status: 'COLLECTED' })])
    const sent = recorded('post', '/organisations/o2/runs/r1/start', onTheWay)
    renderAt('/work/o2/runs/r1')
    await userEvent.click(await screen.findByRole('button', { name: 'Start driving' }))
    await waitFor(() => expect(sent).toHaveLength(1))
  })

  it('gives a run back only with a reason and a second click', async () => {
    answers('/organisations/o2/runs', [run()])
    const sent = recorded('post', '/organisations/o2/runs/r1/withdrawal')
    renderAt('/work/o2/runs/r1')
    await userEvent.type(await screen.findByLabelText('Why can you not drive?'), 'Ill')
    await userEvent.click(screen.getByRole('button', { name: 'Give the run back' }))
    await userEvent.click(screen.getByRole('button', { name: 'Yes, give it back' }))
    await waitFor(() => expect(sent).toEqual([{ reason: 'Ill' }]))
  })

  it('shows somebody who only plans no codes and no addresses', async () => {
    answers('/organisations/o2/runs', [run({ mine: false, driver: 'Bob', stops: [withoutAddress()] })])
    const sent = recorded('put', '/organisations/o2/runs/r1/driver', run())
    renderAt('/work/o2/runs/r1')
    expect(await screen.findByText('Bob drives this run.')).toBeInTheDocument()
    expect(screen.queryByLabelText('Scan or type a box')).not.toBeInTheDocument()
    await userEvent.selectOptions(await screen.findByLabelText('Who drives?'), 'Bob Example')
    await userEvent.click(screen.getByRole('button', { name: 'Change the driver' }))
    await waitFor(() => expect(sent).toEqual([{ driverId: 'u2' }]))
  })
})

describe('driving', () => {
  it('lists the stops and lets the driver change their order', async () => {
    answers('/organisations/o2/runs', [onTheWay])
    const sent = recorded('put', '/organisations/o2/runs/r1/order', onTheWay)
    renderAt('/work/o2/runs/r1')
    expect(await screen.findByRole('link', { name: 'Königstraße 5' })).toHaveAttribute('href', '/work/o2/runs/r1/stops/s1')
    await userEvent.click(screen.getByRole('button', { name: 'Move stop 2 up' }))
    await waitFor(() => expect(sent).toEqual([{ stopIds: ['s2', 's1'] }]))
  })

  it('reports a breakdown', async () => {
    answers('/organisations/o2/runs', [onTheWay])
    const sent = recorded('post', '/organisations/o2/runs/r1/breakdown', onTheWay)
    renderAt('/work/o2/runs/r1')
    await userEvent.type(await screen.findByLabelText('What happened?'), 'Flat tyre')
    await userEvent.click(screen.getByRole('button', { name: 'I cannot go on' }))
    await userEvent.click(screen.getByRole('button', { name: 'Yes, find another driver' }))
    await waitFor(() => expect(sent).toEqual([{ reason: 'Flat tyre' }]))
  })
})

/** Forms with a file sent to an address. The test server cannot read files, so this looks at what the page hands over. */
function formsWithFile(path: string) {
  server.use(http.post(`*/api/v1${path}`, () => HttpResponse.json(onTheWay)))
  const fetching = vi.spyOn(globalThis, 'fetch')
  return () =>
    fetching.mock.calls.flatMap(([address, options]) =>
      String(address).endsWith(path) && options?.body instanceof FormData ? [Object.fromEntries(options.body)] : [],
    )
}

describe('at the door', () => {
  const path = '/work/o2/runs/r1/stops/s1'

  async function scanAndEnterCode() {
    await userEvent.type(await screen.findByLabelText('Scan or type the box'), 'boxaaa22{Enter}')
    await userEvent.type(screen.getByLabelText("The customer's code"), '1234')
  }

  it('shows where to go and proves the delivery with the code of the customer', async () => {
    answers('/organisations/o2/runs', [onTheWay])
    const sent = recorded('post', '/organisations/o2/runs/r1/stops/s1/delivery', onTheWay)
    renderAt(path)
    expect(await screen.findByText('Carla Customer')).toBeInTheDocument()
    expect(screen.getByText('Third floor')).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Call +49 711 5550100' })).toHaveAttribute('href', 'tel:+497115550100')
    expect(screen.queryByLabelText('Photo of the box at the door')).not.toBeInTheDocument()

    await scanAndEnterCode()
    await userEvent.click(screen.getByRole('button', { name: 'Delivered' }))
    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]).toContain('BOXAAA22')
    expect(sent[0]).toContain('1234')
    expect(sent[0]).not.toContain('name="at"')
    expect(await screen.findByRole('heading', { level: 1, name: 'Run RUN777' })).toBeInTheDocument()
    expect(await waiting(alice.loginId)).toEqual([])
  })

  it('stops the driver with the wrong box', async () => {
    answers('/organisations/o2/runs', [onTheWay])
    renderAt(path)
    await userEvent.type(await screen.findByLabelText('Scan or type the box'), 'boxbbb33{Enter}')
    expect(await screen.findByRole('alert')).toHaveTextContent('Stop: this box is for another address.')
    expect(screen.getByRole('button', { name: 'Delivered' })).toBeDisabled()
  })

  it('takes a photo only where the box may be left', async () => {
    answers('/organisations/o2/runs', [
      { ...onTheWay, stops: [stop({ status: 'EN_ROUTE', address: { ...home, unattendedAllowed: true } })] },
    ])
    const sent = formsWithFile('/organisations/o2/runs/r1/stops/s1/delivery')
    renderAt(path)
    await userEvent.type(await screen.findByLabelText('Scan or type the box'), 'boxaaa22{Enter}')
    const photo = new File(['picture'], 'door.jpg', { type: 'image/jpeg' })
    await userEvent.upload(screen.getByLabelText('Photo of the box at the door'), photo)
    await userEvent.click(screen.getByRole('button', { name: 'Delivered' }))
    await waitFor(() => expect(sent()).toHaveLength(1))
    expect(sent()[0]).toEqual({ boxCode: 'BOXAAA22', file: expect.objectContaining({ type: 'image/jpeg', size: 7 }) })
    expect(await screen.findByRole('heading', { level: 1, name: 'Run RUN777' })).toBeInTheDocument()
  })

  it('keeps the proof on the phone without a connection and sends it with its time later', async () => {
    answers('/organisations/o2/runs', [onTheWay])
    server.use(http.post('*/stops/s1/delivery', () => HttpResponse.error()))
    renderAt(path)
    await scanAndEnterCode()
    await userEvent.click(screen.getByRole('button', { name: 'Delivered' }))
    await screen.findByRole('heading', { level: 1, name: 'Run RUN777' })
    expect(await screen.findByText('Saved, not sent yet')).toBeInTheDocument()
    expect(screen.getByText(/1 stop is saved on this phone/)).toBeInTheDocument()

    const sent = recorded('post', '/organisations/o2/runs/r1/stops/s1/delivery', onTheWay)
    window.dispatchEvent(new Event('online'))
    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0]).toContain('name="at"')
    await waitFor(() => expect(screen.queryByText(/saved on this phone/)).not.toBeInTheDocument())
  })

  it('shows a stored proof that the server refuses, so that the driver can correct it', async () => {
    answers('/organisations/o2/runs', [onTheWay])
    server.use(http.post('*/stops/s1/delivery', () => HttpResponse.error()))
    renderAt(path)
    await scanAndEnterCode()
    await userEvent.click(screen.getByRole('button', { name: 'Delivered' }))
    // The stop page shows the notice too, for a moment: a click there would be lost.
    await screen.findByRole('heading', { level: 1, name: 'Run RUN777' })
    await screen.findByText(/1 stop is saved on this phone/)
    server.use(http.post('*/stops/s1/delivery', () => problem(409, "This is not the customer's code.")))
    await userEvent.click(screen.getByRole('button', { name: 'Send now' }))
    expect(await screen.findByText(/BOXAAA22: This is not the customer's code/)).toBeInTheDocument()
    expect(screen.queryByText('Saved, not sent yet')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Record this stop again' }))
    await waitFor(async () => expect(await waiting(alice.loginId)).toEqual([]))
  })

  it('records why a box did not arrive', async () => {
    answers('/organisations/o2/runs', [onTheWay])
    const called = recorded('post', '/organisations/o2/runs/r1/stops/s1/contact', onTheWay)
    const sent = formsWithFile('/organisations/o2/runs/r1/stops/s1/failure')
    renderAt(path)
    await userEvent.click(await screen.findByRole('button', { name: 'I called or wrote to the customer' }))
    await waitFor(() => expect(called).toHaveLength(1))

    await userEvent.click(screen.getByRole('button', { name: 'I cannot deliver this box' }))
    await userEvent.selectOptions(screen.getByLabelText('Why?'), 'The box is damaged')
    await userEvent.type(screen.getByLabelText('What happened?'), 'Crushed')
    const send = screen.getByRole('button', { name: 'Record it' })
    expect(send).toBeDisabled()
    await userEvent.upload(
      screen.getByLabelText('Photo of the damage'),
      new File(['picture'], 'box.png', { type: 'image/png' }),
    )
    await userEvent.click(send)
    await waitFor(() => expect(sent()).toHaveLength(1))
    expect(sent()[0]).toEqual({
      reason: 'DAMAGED',
      note: 'Crushed',
      file: expect.objectContaining({ type: 'image/png', size: 7 }),
    })
  })
})
