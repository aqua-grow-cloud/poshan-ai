import type { Market } from '@/services/api/markets'

type Words = { houseNumber: string; street: string; city: string }

/** What the parts of an address are called, by the form of address of a market. */
export const ADDRESS_WORDS: Record<Market['addressForm'], Words> = {
  STREET_AND_NUMBER: { street: 'Street', houseNumber: 'House number', city: 'City' },
  BUILDING_AND_STREET: { houseNumber: 'Flat, floor and building', street: 'Street and area', city: 'City' },
}
export const REGION_WORDS = { label: 'State', choose: 'Please choose' }

/** The label of a postcode field, such as "PIN code". */
export const postcodeLabel = ({ postcodeName }: Market) => postcodeName.charAt(0).toUpperCase() + postcodeName.slice(1)

export const postcodeHelp = ({ name, postcodeName, postcodeExample }: Market) =>
  `A ${postcodeName} in ${name} looks like ${postcodeExample}.`

/** Many people write 500 001; the server forgives spaces as well. */
export function isPostcodeOf({ postcodePattern }: Market, value: string) {
  const pattern = new RegExp(`^(?:${postcodePattern})$`)
  return pattern.test(value.trim()) || pattern.test(value.replaceAll(/\s/g, ''))
}

/** The number keys of a phone where a postcode has only digits. */
export const postcodeKeys = ({ postcodeExample }: Market) => (/^\d+$/.test(postcodeExample) ? 'numeric' : 'text')
