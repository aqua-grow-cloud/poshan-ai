import { expect, it } from 'vitest'
import { asCsv, type Counts, deliveredShare } from './figures'

const counts = (some: Partial<Counts>): Counts => ({
  confirmed: 0,
  waiting: 0,
  accepted: 0,
  packed: 0,
  onTheWay: 0,
  delivered: 0,
  failed: 0,
  cancelled: 0,
  ...some,
})

it('gives the delivered share only when every meal has an outcome', () => {
  expect(deliveredShare(counts({ confirmed: 200, delivered: 196, failed: 4 }))).toBe(98)
  expect(deliveredShare(counts({ confirmed: 200, delivered: 199, cancelled: 1 }))).toBe(99)
  expect(deliveredShare(counts({ confirmed: 200, delivered: 196, onTheWay: 4 }))).toBeNull()
  expect(deliveredShare(counts({}))).toBeNull()
})

it('writes a table in which a name can never become a formula', () => {
  expect(asCsv([['Kitchen', 3], ['=HYPERLINK("x")', 0], ['A, "B"', 1]])).toBe(
    '"Kitchen","3"\r\n"\'=HYPERLINK(""x"")","0"\r\n"A, ""B""","1"',
  )
})
