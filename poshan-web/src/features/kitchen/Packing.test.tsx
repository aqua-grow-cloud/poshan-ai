import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Schemas } from '@/services/api/contract'
import { answers } from '@/test/customer'
import { alice, commercialService, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'
import { kitchen, recorded, worksFor } from '@/test/work'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

const dal = { code: 'PDAL22', name: 'Dal with rice', category: 'LUNCH', allergens: ['MILK'], packed: false, held: false } as const
const box: Schemas['BoxView'] = {
  code: 'BOXAAA22',
  firstName: 'Carla',
  serviceDate: '2027-01-05',
  window: 'MIDDAY',
  pickupAt: '2027-01-05T09:00:00Z',
  status: 'OPEN',
  needsCheck: false,
  meals: [
    { ...dal, allergens: ['MILK'] },
    { ...dal, code: 'PSTEW2', name: 'Stew', category: 'DINNER', allergens: [], packed: true },
  ],
}

beforeEach(() => {
  localStorage.clear()
  sessionStorage.clear()
  commercialService(true)
  signedInAs(alice)
  answers('/me/permissions', [])
  worksFor(kitchen)
  answers('/kitchens/k1/boxes', [box, { ...box, code: 'BOXBBB33', firstName: 'Dora', status: 'PACKED', needsCheck: true }])
})

describe('the boxes of a day', () => {
  it('shows what is still to pack, and never an address', async () => {
    renderAt('/work/o1/packing?day=2027-01-04')
    expect(await screen.findByText('0 of 2 boxes are packed')).toBeInTheDocument()
    const row = screen.getByRole('listitem', { name: 'BOXAAA22' })
    expect(within(row).getByText(/Carla/)).toBeInTheDocument()
    expect(within(row).getByText('1 of 2 portions')).toBeInTheDocument()
    expect(within(screen.getByRole('listitem', { name: 'BOXBBB33' })).getByText('Take a meal out')).toBeInTheDocument()
  })

  it('opens the box that was scanned, however the code was written', async () => {
    renderAt('/work/o1/packing?day=2027-01-04')
    const scan = await screen.findByLabelText('Scan or type a box')
    await userEvent.type(scan, 'nonsense{Enter}')
    expect(await screen.findByRole('alert')).toHaveTextContent('NONSENSE is not a box of this day.')
    await userEvent.type(scan, ' boxaaa22{Enter}')
    expect(await screen.findByRole('heading', { level: 1, name: 'Box BOXAAA22' })).toBeInTheDocument()
  })
})

describe('one box', () => {
  const path = '/work/o1/packing/2027-01-04/BOXAAA22'

  it('takes a portion in with a scan, ready for the next one', async () => {
    const sent = recorded('post', '/kitchens/k1/boxes/BOXAAA22/meals', box)
    renderAt(path)
    const scan = await screen.findByLabelText('Scan or type a portion')
    await userEvent.type(scan, 'pdal22{Enter}')
    await waitFor(() => expect(sent).toEqual([{ mealCode: 'PDAL22' }]))
    expect(await screen.findByText('PDAL22 is in the box.')).toBeInTheDocument()
    expect(scan).toHaveValue('')
    expect(scan).toHaveFocus()
    expect(screen.getByRole('button', { name: 'Close the box' })).toBeDisabled()
  })

  it('stops a portion of another customer loudly', async () => {
    server.use(
      http.post('*/boxes/BOXAAA22/meals', () => problem(409, 'Stop: this portion belongs in another box.')),
    )
    renderAt(path)
    await userEvent.type(await screen.findByLabelText('Scan or type a portion'), 'PXXX22{Enter}')
    expect(await screen.findByRole('alert')).toHaveTextContent('Stop: this portion belongs in another box.')
  })

  it('closes when everything is in, labelled, sealed and cold', async () => {
    answers('/kitchens/k1/boxes', [{ ...box, meals: box.meals.map((meal) => ({ ...meal, packed: true })) }])
    const sent = recorded('post', '/kitchens/k1/boxes/BOXAAA22/completion', { ...box, status: 'PACKED' })
    renderAt(path)
    await userEvent.type(await screen.findByLabelText('Temperature in the box in °C'), '4')
    await userEvent.click(screen.getByLabelText('The label is on the box.'))
    const close = screen.getByRole('button', { name: 'Close the box' })
    expect(close).toBeDisabled()
    await userEvent.click(screen.getByLabelText('The box is sealed.'))
    await userEvent.click(close)
    await waitFor(() => expect(sent).toEqual([{ celsius: 4, labelled: true, sealed: true }]))
  })

  it('asks to take out a stopped meal of a packed box', async () => {
    const sent = recorded('post', '/kitchens/k1/boxes/BOXBBB33/removal-confirmed', box)
    renderAt('/work/o1/packing/2027-01-04/BOXBBB33')
    expect(await screen.findByText(/Open the box, take out every meal that is not listed here/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'I took it out and sealed the box again' }))
    await waitFor(() => expect(sent).toHaveLength(1))
  })
})

describe('labels', () => {
  it('prints a label for the box and a sticker for every portion', async () => {
    answers('/kitchens/k1/boxes/BOXAAA22/label', {
      code: 'BOXAAA22',
      firstName: 'Carla',
      kitchen: 'West',
      kitchenAddress: 'Herdweg 1, 70173 Stuttgart',
      handledInKitchen: ['NUTS'],
      packedOn: '2027-01-04',
      serviceDate: '2027-01-05',
      meals: [
        {
          code: 'PDAL22',
          name: 'Dal with rice',
          portionG: 300,
          ingredients: ['Lentils', 'Rice'],
          allergens: ['MILK'],
          diets: ['VEGETARIAN'],
          useBy: '2027-01-06',
          storage: 'Refrigerated',
          reheating: 'Five minutes',
        },
      ],
    })
    renderAt('/work/o1/labels/2027-01-04?box=BOXAAA22')
    const label = await screen.findByRole('article', { name: 'Label of box BOXAAA22' })
    expect(within(label).getByRole('img', { name: 'Code BOXAAA22' })).toBeInTheDocument()
    expect(within(label).getByText('Herdweg 1, 70173 Stuttgart')).toBeInTheDocument()
    expect(within(label).getByText('Lentils, Rice')).toBeInTheDocument()
    expect(within(label).getByText('Milk')).toBeInTheDocument()
    expect(within(label).getByText(/may contain traces of: Nuts/i)).toBeInTheDocument()
    expect(within(label).getByText(/6 January 2027/)).toBeInTheDocument()
    const sticker = screen.getByRole('article', { name: 'Sticker of portion PDAL22' })
    expect(within(sticker).getByRole('img', { name: 'Code PDAL22' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Print' })).toBeInTheDocument()
    expect(screen.queryByRole('img', { name: 'Vegetarian' })).not.toBeInTheDocument()
    expect(screen.queryByText(/Lic\. No\./)).not.toBeInTheDocument()
  })

  it('carries the mark, the licence numbers and the allergens by their names in India', async () => {
    worksFor({ ...kitchen, market: 'IN' })
    const portion = { portionG: 300, ingredients: ['Rice'], useBy: '2027-01-06', storage: null, reheating: null }
    answers('/kitchens/k1/boxes/BOXAAA22/label', {
      code: 'BOXAAA22',
      firstName: 'Carla',
      kitchen: 'West',
      kitchenAddress: 'Road 12, Hyderabad, Telangana 500001',
      kitchenLicence: '10012345000123',
      handledInKitchen: ['SOYBEANS'],
      packedOn: '2027-01-04',
      serviceDate: '2027-01-05',
      meals: [
        { ...portion, code: 'PDAL22', name: 'Dal', allergens: ['SESAME', 'MILK'], diets: ['VEGETARIAN'] },
        { ...portion, code: 'PEGG22', name: 'Egg curry', allergens: ['EGGS'], diets: [] },
      ],
    })
    renderAt('/work/o1/labels/2027-01-04?box=BOXAAA22')
    const box = within(await screen.findByRole('article', { name: 'Label of box BOXAAA22' }))
    expect(within(box.getByRole('heading', { name: /Dal/ })).getByRole('img', { name: 'Vegetarian' })).toBeInTheDocument()
    expect(within(box.getByRole('heading', { name: /Egg curry/ })).getByRole('img', { name: 'Not vegetarian' })).toBeInTheDocument()
    // Sesame need not be named in India, but nobody may miss it.
    expect(box.getByText('Milk, Sesame')).toBeInTheDocument()
    expect(box.getByText('Egg')).toBeInTheDocument()
    expect(box.getAllByText('Contains')).toHaveLength(2)
    expect(box.getByText(/traces of: Soy\./)).toBeInTheDocument()
    expect(box.getByText('FSSAI Lic. No. 10012345000123')).toBeInTheDocument()
    expect(box.getByText('Sold by Poshan AI, FSSAI Lic. No. 20012345000123')).toBeInTheDocument()
    const sticker = within(screen.getByRole('article', { name: 'Sticker of portion PEGG22' }))
    expect(sticker.getByRole('img', { name: 'Not vegetarian' })).toBeInTheDocument()
  })
})

describe('handing over', () => {
  const handover: Schemas['HandoverView'] = {
    runCode: 'RUN777',
    status: 'ACCEPTED',
    courier: 'City Bikes',
    driver: 'Dave',
    pickupAt: '2027-01-05T09:00:00Z',
    expectedBoxes: 2,
    boxes: [
      { code: 'BOXAAA22', status: 'PACKED', scannedByKitchen: true, scannedByDriver: true },
      { code: 'BOXBBB33', status: 'PACKED', scannedByKitchen: false, scannedByDriver: false },
    ],
    confirmedByKitchen: null,
    kitchenConfirmedAt: null,
    confirmedByDriver: null,
    driverConfirmedAt: null,
    boxesHandedOver: null,
    celsius: null,
  }

  it('finds the run by the code of the driver and gives the boxes out', async () => {
    answers('/kitchens/k1/handovers/RUN777', handover)
    const given = recorded('post', '/kitchens/k1/handovers/RUN777/boxes', handover)
    const confirmed = recorded('post', '/kitchens/k1/handovers/RUN777/confirmation', handover)
    renderAt('/work/o1/handover')
    await userEvent.type(await screen.findByLabelText("Scan or type the driver's code"), 'run777{Enter}')

    expect(await screen.findByText(/City Bikes/)).toBeInTheDocument()
    expect(screen.getByText('1 of 2 boxes given out')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Scan or type a box'), 'boxbbb33{Enter}')
    await waitFor(() => expect(given).toEqual([{ boxCode: 'BOXBBB33' }]))

    await userEvent.type(screen.getByLabelText('How many boxes did you count?'), '2')
    await userEvent.type(screen.getByLabelText('Temperature of the boxes in °C'), '4.5')
    await userEvent.click(screen.getByRole('button', { name: 'Confirm the handover' }))
    await waitFor(() => expect(confirmed).toEqual([{ boxes: 2, celsius: 4.5 }]))
  })

  it('shows the record when both have confirmed', async () => {
    answers('/kitchens/k1/handovers/RUN777', {
      ...handover,
      status: 'COLLECTED',
      confirmedByKitchen: 'Alice Example',
      kitchenConfirmedAt: '2027-01-05T09:05:00Z',
      confirmedByDriver: 'Dave Driver',
      driverConfirmedAt: '2027-01-05T09:06:00Z',
      boxesHandedOver: 2,
      celsius: 4.5,
    })
    renderAt('/work/o1/handover?run=RUN777')
    expect(await screen.findByText('2 boxes were handed over at 4.5 °C.')).toBeInTheDocument()
    expect(screen.getByText(/Dave Driver/)).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Confirm the handover' })).not.toBeInTheDocument()
  })
})
