import type { WeekMeal } from './api'
import { NUTRIENTS } from '@/components/words/format'
import { CATEGORY, keysOf } from '@/components/words/words'

/** A sum or average, and the meals whose value nobody knows. Null when no value is known at all. */
export type Total = { value: number | null; missing: string[] }

const NOT_COMING = new Set<WeekMeal['status']>(['SKIPPED', 'FAILED', 'CANCELLED'])
export const isComing = (meal: WeekMeal) => !NOT_COMING.has(meal.status)

/** What one person eats: of every kind of meal, one portion that comes. */
const eaten = (meals: WeekMeal[]) =>
  keysOf(CATEGORY).flatMap((category) => {
    const portions = meals.filter((meal) => meal.category === category && isComing(meal))
    return portions.sort((a, b) => a.portionNo - b.portionNo).slice(0, 1)
  })

/** The totals of one day in the order of NUTRIENTS, or null when nothing is eaten that day. */
export function dayNutrition(meals: WeekMeal[]): Total[] | null {
  const counted = eaten(meals)
  if (counted.length === 0) {
    return null
  }
  return NUTRIENTS.map(({ key }) => {
    const values = counted.map((meal) => meal.details?.nutrition?.[key])
    const known = values.filter((value) => typeof value === 'number')
    return {
      value: known.length === 0 ? null : known.reduce((sum, value) => sum + value, 0),
      missing: counted.filter((_, index) => typeof values[index] !== 'number').map((meal) => meal.name),
    }
  })
}

/** The average over the days on which something is eaten. */
export function weekAverage(meals: WeekMeal[]): Total[] | null {
  const days = [...new Set(meals.map((meal) => meal.date))]
    .map((date) => dayNutrition(meals.filter((meal) => meal.date === date)))
    .filter((day) => day !== null)
  if (days.length === 0) {
    return null
  }
  return NUTRIENTS.map((_, index) => {
    const totals = days.map((day) => day[index] as Total)
    const known = totals.map((total) => total.value).filter((value) => value !== null)
    return {
      value: known.length === 0 ? null : known.reduce((sum, value) => sum + value, 0) / known.length,
      missing: [...new Set(totals.flatMap((total) => total.missing))],
    }
  })
}
