import type { Schemas } from '@/services/api/contract'

export const home: NonNullable<Schemas['StopView']['address']> = {
  recipientName: 'Carla Customer',
  street: 'Königstraße',
  houseNumber: '5',
  postcode: '70173',
  city: 'Stuttgart',
  phone: '+49 711 5550100',
  instructions: 'Third floor',
  unattendedAllowed: false,
}

/** The server leaves the address out for everybody but the driver. */
export function withoutAddress(changes: Partial<Schemas['StopView']> = {}): Schemas['StopView'] {
  const { address: _, ...others } = stop(changes)
  return others
}

export function stop(changes: Partial<Schemas['StopView']> = {}): Schemas['StopView'] {
  return {
    id: 's1',
    stopNo: 1,
    boxCode: 'BOXAAA22',
    postcode: '70173',
    status: 'WAITING',
    scannedByKitchen: false,
    scannedByDriver: false,
    expectedAt: null,
    contactedAt: null,
    finishedAt: null,
    proof: null,
    failure: null,
    note: null,
    address: home,
    ...changes,
  }
}

/** A run with two stops that the reader drives. */
export function run(changes: Partial<Schemas['RunView']> = {}): Schemas['RunView'] {
  return {
    id: 'r1',
    code: 'RUN777',
    status: 'ACCEPTED',
    kitchen: 'West',
    kitchenAddress: 'Herdweg 1, 70173 Stuttgart',
    kitchenPhone: '+49 711 1234567',
    takenOver: false,
    serviceDate: '2027-01-05',
    pickupAt: '2027-01-05T09:00:00Z',
    windowFrom: '2027-01-05T10:00:00Z',
    windowTo: '2027-01-05T12:00:00Z',
    driverId: 'u1',
    driver: 'Alice',
    mine: true,
    payCents: 350,
    kitchenConfirmed: false,
    driverConfirmed: false,
    stops: [stop(), stop({ id: 's2', stopNo: 2, boxCode: 'BOXBBB33', postcode: '70174', address: { ...home, houseNumber: '7' } })],
    ...changes,
  }
}
