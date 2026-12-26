import type { Schemas } from '@/services/api/contract'

const LOCALE = 'en-GB'
/** A calendar day such as 2027-01-04, without a time zone moving it. */
const dayFormat = (options: Intl.DateTimeFormatOptions) => {
  const format = new Intl.DateTimeFormat(LOCALE, { timeZone: 'UTC', ...options })
  return (day: string) => format.format(new Date(`${day}T00:00:00Z`))
}
export const date = dayFormat({ day: 'numeric', month: 'long', year: 'numeric' })
export const month = dayFormat({ month: 'long', year: 'numeric' })
export const weekdayAndDate = dayFormat({ weekday: 'long', day: 'numeric', month: 'long' })

const DAY = { day: 'numeric', month: 'long', year: 'numeric' } as const
const CLOCK = { hour: '2-digit', minute: '2-digit' } as const

const instantFormat = (options: Intl.DateTimeFormatOptions) => {
  const format = new Intl.DateTimeFormat(LOCALE, options)
  return (instant: string) => format.format(new Date(instant))
}
const todayIn = (timeZone?: string) => {
  const format = new Intl.DateTimeFormat('en-CA', { timeZone })
  return () => format.format(new Date())
}

/** Rupees are grouped in lakhs: ₹1,50,000. */
const moneyLocale = (currency: string) => (currency === 'INR' ? 'en-IN' : LOCALE)

function createFormats(currency: string, timeZone: string) {
  const amounts = new Intl.NumberFormat(moneyLocale(currency), { style: 'currency', currency })
  return {
    currency,
    /** @param cents hundredths of the currency: cents or paise */
    money: (cents: number) => amounts.format(cents / 100),
    time: instantFormat({ timeZone, ...CLOCK }),
    moment: instantFormat({ timeZone, weekday: 'long', day: 'numeric', month: 'long', ...CLOCK }),
    /** The day of a moment. */
    dayOf: instantFormat({ timeZone, ...DAY }),
    /** Today there, as 2027-01-04. */
    today: todayIn(timeZone),
  }
}
export type Formats = ReturnType<typeof createFormats>

const known = new Map<string, Formats>()
/** Amounts and times of a market: those at the customer's door, wherever the phone is. */
export function formatsOf({ currency, timeZone }: { currency: string; timeZone: string }): Formats {
  const key = `${currency} ${timeZone}`
  const formats = known.get(key) ?? createFormats(currency, timeZone)
  known.set(key, formats)
  return formats
}

/** For what belongs to no market, such as the audit log: the time where the reader is, with the name of the zone. */
export const here = {
  moment: instantFormat({ ...DAY, ...CLOCK, timeZoneName: 'short' }),
  dayOf: instantFormat(DAY),
  /** Without the zone: only for something that has just happened on this device. */
  time: instantFormat(CLOCK),
  today: todayIn(),
  /** The moment at which a day begins, also when the clocks change. */
  startOfDay: (day: string) => new Date(`${day}T00:00:00`).toISOString(),
}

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
