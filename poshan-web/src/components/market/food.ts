import { ALLERGEN, type Allergen, type Diet, keysOf } from '@/components/words/words'
import type { Market } from '@/services/api/markets'
import { useMarket } from './useFormats'

/**
 * The allergens by the names they have in a country: first those that have to be named there, then the others. None is
 * left out, because somebody can be allergic to it all the same.
 */
export function useAllergens(code?: string): Record<Allergen, string> {
  const { allergens } = useMarket(code)
  const required = keysOf(ALLERGEN).filter((key) => allergens[key])
  const others = keysOf(ALLERGEN).filter((key) => !allergens[key])
  return Object.fromEntries([...required, ...others].map((key) => [key, allergens[key] ?? ALLERGEN[key]])) as Record<
    Allergen,
    string
  >
}

/** What the mark says in words; undefined where meals carry none. */
export const dietMark = (market: Market, diets: readonly Diet[]) =>
  market.vegetarianMark ? (diets.includes('VEGETARIAN') ? 'Vegetarian' : 'Not vegetarian') : undefined

/** The name of a meal where no mark can be drawn, such as in a list to choose from. */
export function useMarkedName(code?: string): (meal: { name: string; diets: readonly Diet[] }) => string {
  const market = useMarket(code)
  return ({ name, diets }) => {
    const mark = dietMark(market, diets)
    return mark ? `${name} (${mark.toLowerCase()})` : name
  }
}
