const berlin = new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Berlin' })
const asDay = (date: Date) => date.toISOString().slice(0, 10)

/** Today where everything is cooked and delivered, as 2027-01-04. */
export const today = () => berlin.format(new Date())

export function addDays(day: string, days: number): string {
  const date = new Date(`${day}T00:00:00Z`)
  date.setUTCDate(date.getUTCDate() + days)
  return asDay(date)
}

/** The moment at which a day begins there, also when the clocks change. */
export function startOfDay(day: string): string {
  const midnight = Date.parse(`${day}T00:00:00Z`)
  const summer = new Date(midnight - 2 * 3_600_000)
  return (berlin.format(summer) === day ? summer : new Date(midnight - 3_600_000)).toISOString()
}

export const mondayOf = (day: string) => addDays(day, -((new Date(`${day}T00:00:00Z`).getUTCDay() + 6) % 7))

export const isDay = (value: string | null): value is string =>
  value !== null && /^\d{4}-\d{2}-\d{2}$/.test(value) && !Number.isNaN(Date.parse(value))

/** This month and those before it, the newest first, as 2027-01. */
export function lastMonths(count: number): string[] {
  const [year = 0, month = 0] = today().split('-').map(Number)
  return Array.from({ length: count }, (_, back) => asDay(new Date(Date.UTC(year, month - 1 - back, 1))).slice(0, 7))
}
