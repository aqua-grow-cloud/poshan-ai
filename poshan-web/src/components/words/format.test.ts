import { afterEach, describe, expect, it, vi } from 'vitest'
import { formatsOf, here, portions } from './format'

const germany = formatsOf({ currency: 'EUR', timeZone: 'Europe/Berlin' })
const india = formatsOf({ currency: 'INR', timeZone: 'Asia/Kolkata' })

afterEach(() => void vi.useRealTimers())

it('counts one portion like people do', () => {
  expect([0, 1, 2].map(portions)).toEqual(['0 portions', '1 portion', '2 portions'])
})

describe('amounts and times of a market', () => {
  it('writes amounts in its currency, and rupees in lakhs', () => {
    expect([890, -2000, 150_000_00].map(germany.money)).toEqual(['€8.90', '-€20.00', '€150,000.00'])
    expect([18_000, 150_000_00].map(india.money)).toEqual(['₹180.00', '₹1,50,000.00'])
  })

  it('writes one moment as the time at each place', () => {
    const lock = '2027-01-07T06:30:00Z'
    expect([germany.time(lock), india.time(lock)]).toEqual(['07:30', '12:00'])
    expect(india.moment('2027-01-07T19:00:00Z')).toBe('Friday 8 January at 00:30')
    expect(germany.dayOf('2027-01-07T19:00:00Z')).toBe('7 January 2027')
  })

  it('knows that the day begins earlier in India', () => {
    vi.useFakeTimers({ now: new Date('2027-01-04T20:00:00Z'), toFake: ['Date'] })
    expect([germany.today(), india.today()]).toEqual(['2027-01-04', '2027-01-05'])
  })
})

it('writes what belongs to no market in the time of the reader, and names the zone', () => {
  expect(here.moment('2027-01-04T10:00:00Z')).toBe('4 January 2027 at 19:00 GMT+9')
  expect(here.startOfDay('2027-01-04')).toBe('2027-01-03T15:00:00.000Z')
})
