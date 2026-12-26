import { expect, it } from 'vitest'
import { addDays, isDay, mondayOf } from './days'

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
