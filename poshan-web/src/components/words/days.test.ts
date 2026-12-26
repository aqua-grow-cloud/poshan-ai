import { expect, it, vi } from 'vitest'
import { addDays, isDay, lastMonths, mondayOf, startOfDay } from './days'

it('counts days across months, years and the change to summer time', () => {
  expect(addDays('2026-12-31', 1)).toBe('2027-01-01')
  expect(addDays('2027-03-27', 2)).toBe('2027-03-29')
  expect(addDays('2027-01-04', -7)).toBe('2026-12-28')
})

it('finds the Monday of any day', () => {
  expect(mondayOf('2027-01-04')).toBe('2027-01-04')
  expect(mondayOf('2027-01-10')).toBe('2027-01-04')
  expect(mondayOf('2027-01-11')).toBe('2027-01-11')
})

it('does not take just any text for a day', () => {
  expect(isDay('2027-01-04')).toBe(true)
  expect([null, '', 'monday', '2027-13-01'].map(isDay)).toEqual([false, false, false, false])
})

it('knows when a day begins in Germany, also when the clocks change', () => {
  expect(startOfDay('2027-01-04')).toBe('2027-01-03T23:00:00.000Z')
  expect(startOfDay('2027-07-01')).toBe('2027-06-30T22:00:00.000Z')
  // In the night to 28 March the clocks go forward, in the night to 31 October back.
  expect(startOfDay('2027-03-28')).toBe('2027-03-27T23:00:00.000Z')
  expect(startOfDay('2027-03-29')).toBe('2027-03-28T22:00:00.000Z')
  expect(startOfDay('2027-10-31')).toBe('2027-10-30T22:00:00.000Z')
  expect(startOfDay('2027-11-01')).toBe('2027-10-31T23:00:00.000Z')
})

it('lists the last months across the turn of the year', () => {
  vi.useFakeTimers({ now: new Date('2027-02-28T23:30:00Z'), toFake: ['Date'] })
  expect(lastMonths(4)).toEqual(['2027-03', '2027-02', '2027-01', '2026-12'])
  vi.useRealTimers()
})
