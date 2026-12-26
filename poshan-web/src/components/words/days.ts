const berlin = new Intl.DateTimeFormat('en-CA', { timeZone: 'Europe/Berlin' })
const asDay = (date: Date) => date.toISOString().slice(0, 10)

/** Today where everything is cooked and delivered, as 2027-01-04. */
export const today = () => berlin.format(new Date())

export function addDays(day: string, days: number): string {
  const date = new Date(`${day}T00:00:00Z`)
  date.setUTCDate(date.getUTCDate() + days)
  return asDay(date)
}

export const mondayOf = (day: string) => addDays(day, -((new Date(`${day}T00:00:00Z`).getUTCDay() + 6) % 7))

export const isDay = (value: string | null): value is string =>
  value !== null && /^\d{4}-\d{2}-\d{2}$/.test(value) && !Number.isNaN(Date.parse(value))
