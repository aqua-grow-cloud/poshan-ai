import type { Schemas } from '@/services/api/contract'

const LOCALE = 'en-GB'
// Everything is cooked and delivered in Germany; times are those at the customer's door, wherever the phone is.
const TIME_ZONE = 'Europe/Berlin'

/** @param cents hundredths of the currency: cents or paise */
export const money = (cents: number, currency = 'EUR') =>
  new Intl.NumberFormat(LOCALE, { style: 'currency', currency }).format(cents / 100)

/** A calendar day such as 2027-01-04, without a time zone moving it. */
const dayFormat = (options: Intl.DateTimeFormatOptions) => {
  const format = new Intl.DateTimeFormat(LOCALE, { timeZone: 'UTC', ...options })
  return (day: string) => format.format(new Date(`${day}T00:00:00Z`))
}
export const date = dayFormat({ day: 'numeric', month: 'long', year: 'numeric' })
export const month = dayFormat({ month: 'long', year: 'numeric' })
export const weekdayAndDate = dayFormat({ weekday: 'long', day: 'numeric', month: 'long' })

const timeFormat = new Intl.DateTimeFormat(LOCALE, { timeZone: TIME_ZONE, hour: '2-digit', minute: '2-digit' })
export const time = (instant: string) => timeFormat.format(new Date(instant))
const momentFormat = new Intl.DateTimeFormat(LOCALE, {
  timeZone: TIME_ZONE,
  weekday: 'long',
  day: 'numeric',
  month: 'long',
  hour: '2-digit',
  minute: '2-digit',
})
export const moment = (instant: string) => momentFormat.format(new Date(instant))

/** For papers people keep: with the year. */
const recordFormat = new Intl.DateTimeFormat(LOCALE, {
  timeZone: TIME_ZONE,
  day: 'numeric',
  month: 'long',
  year: 'numeric',
  hour: '2-digit',
  minute: '2-digit',
})
export const momentWithYear = (instant: string) => recordFormat.format(new Date(instant))
const instantDay = new Intl.DateTimeFormat(LOCALE, { timeZone: TIME_ZONE, day: 'numeric', month: 'long', year: 'numeric' })
/** The day of a moment. */
export const dayOf = (instant: string) => instantDay.format(new Date(instant))

export const NOT_AVAILABLE = 'Not available'
/** A value nobody knows is never shown as zero (BR-12). */
export const amount = (value: number | null | undefined, unit: string, digits = 0) =>
  value === null || value === undefined
    ? NOT_AVAILABLE
    : `${value.toLocaleString(LOCALE, { maximumFractionDigits: digits })} ${unit}`

type Nutrients = Schemas['Nutrients']
type Nutrient = Schemas['DayNutrition']['missing'][number]
export const NUTRIENTS: { key: keyof Nutrients; id: Nutrient; label: string; unit: string; digits: number }[] = [
  { key: 'kcal', id: 'KCAL', label: 'Energy', unit: 'kcal', digits: 0 },
  { key: 'proteinG', id: 'PROTEIN', label: 'Protein', unit: 'g', digits: 1 },
  { key: 'carbsG', id: 'CARBS', label: 'Carbohydrate', unit: 'g', digits: 1 },
  { key: 'fatG', id: 'FAT', label: 'Fat', unit: 'g', digits: 1 },
  { key: 'fibreG', id: 'FIBRE', label: 'Fibre', unit: 'g', digits: 1 },
]

export const portions = (count: number) => (count === 1 ? '1 portion' : `${count} portions`)
