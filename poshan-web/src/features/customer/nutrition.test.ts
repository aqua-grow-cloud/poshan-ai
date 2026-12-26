import { describe, expect, it } from 'vitest'
import { meal, oats, weekMeal } from '@/test/customer'
import { dayNutrition, weekAverage } from './nutrition'

const kcal = 0
const fibre = 4

describe('Nutrition of a week', () => {
  it('adds up the meals that come, one portion of each', () => {
    const day = dayNutrition([
      weekMeal({ category: 'BREAKFAST', details: oats }),
      weekMeal({ category: 'LUNCH' }),
      weekMeal({ category: 'LUNCH', portionNo: 2 }),
    ])

    expect(day?.[kcal]).toEqual({ value: 1024.8, missing: [] })
  })

  it('leaves out what was skipped, failed or cancelled', () => {
    const day = dayNutrition([
      weekMeal({ status: 'SKIPPED' }),
      weekMeal({ category: 'DINNER', status: 'FAILED' }),
      weekMeal({ category: 'BREAKFAST', status: 'CANCELLED' }),
      weekMeal({ category: 'LUNCH', portionNo: 2, status: 'DELIVERED' }),
    ])

    expect(day?.[kcal]?.value).toBe(512.4)
    expect(dayNutrition([weekMeal({ status: 'SKIPPED' })])).toBeNull()
  })

  it('names the meal without a value instead of counting it as zero', () => {
    const known = meal({ nutrition: { kcal: 100, fibreG: 5 } })
    const day = dayNutrition([weekMeal({ category: 'BREAKFAST', details: known }), weekMeal()])

    expect(day?.[fibre]).toEqual({ value: 5, missing: ['Lentils with rice'] })
    expect(dayNutrition([weekMeal()])?.[fibre]).toEqual({ value: null, missing: ['Lentils with rice'] })
  })

  it('averages over the days that have meals', () => {
    const other = meal({ nutrition: { kcal: 300 } })
    const average = weekAverage([
      weekMeal({ details: meal({ nutrition: { kcal: 100 } }) }),
      weekMeal({ date: '2027-01-05', details: other }),
      weekMeal({ date: '2027-01-06', status: 'SKIPPED' }),
    ])

    expect(average?.[kcal]).toEqual({ value: 200, missing: [] })
  })
})
