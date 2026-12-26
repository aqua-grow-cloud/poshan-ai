import { useSyncExternalStore } from 'react'
import { useMarkets } from '@/components/market/useFormats'
import type { Market } from '@/services/api/markets'

const KEY = 'poshan.country'
const listeners = new Set<() => void>()
/** Only used where the browser does not let us store anything: the choice then lasts until the page is closed. */
let unstored: string | null = null

function read() {
  try {
    return localStorage.getItem(KEY) ?? unstored
  } catch {
    return unstored
  }
}

export function chooseCountry(code: string) {
  try {
    localStorage.setItem(KEY, code)
  } catch {
    unstored = code
  }
  listeners.forEach((listener) => listener())
}

function subscribe(listener: () => void) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

const zoneName = (timeZone?: string) =>
  new Intl.DateTimeFormat('en', { timeZone, timeZoneName: 'long' }).formatToParts().find(({ type }) => type === 'timeZoneName')
    ?.value

/** Where the device is, as far as its clock tells. Some browsers call Asia/Kolkata Asia/Calcutta, so names count too. */
function nearest(open: Market[]) {
  const here = Intl.DateTimeFormat().resolvedOptions().timeZone
  return open.find(({ timeZone }) => timeZone === here) ?? open.find(({ timeZone }) => zoneName(timeZone) === zoneName())
}

/** The country somebody shops in: what they chose, else where their device is. Only open countries can be chosen. */
export function useCountry(): { country: Market; countries: Market[] } {
  const markets = useMarkets()
  const chosen = useSyncExternalStore(subscribe, read)
  const countries = markets.filter(({ open }) => open)
  const country = countries.find(({ code }) => code === chosen) ?? nearest(countries) ?? countries[0] ?? markets[0]
  if (!country) {
    throw new Error('This installation has no market')
  }
  return { country, countries }
}
