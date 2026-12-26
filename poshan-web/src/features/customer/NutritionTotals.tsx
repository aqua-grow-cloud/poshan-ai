import type { WeekMeal } from './api'
import { amount, NUTRIENTS } from '@/components/words/format'
import { dayNutrition, weekAverage } from './nutrition'
import { card } from '@/components/ui/parts'
import { text } from './text'

const words = text.nutrition

export function DayNutrition({ meals }: { meals: WeekMeal[] }) {
  const totals = dayNutrition(meals)
  if (!totals) {
    return null
  }
  return (
    <p className="border-t border-border pt-3 text-xs text-muted">
      {NUTRIENTS.map((row, index) => {
        const total = totals[index]
        const incomplete = total && total.value !== null && total.missing.length > 0 ? ` (${words.incomplete})` : ''
        return `${row.label}: ${amount(total?.value, row.unit)}${incomplete}`
      }).join(' · ')}
    </p>
  )
}

export function WeekNutrition({ meals }: { meals: WeekMeal[] }) {
  const averages = weekAverage(meals)
  if (!averages) {
    return null
  }
  return (
    <section className={`${card} space-y-2 overflow-x-auto`}>
      <table className="w-full max-w-xl text-sm">
        <caption className="pb-2 text-left text-lg font-semibold">{words.average}</caption>
        <tbody>
          {NUTRIENTS.map((row, index) => (
            <tr key={row.key} className="border-t border-border align-top">
              <th scope="row" className="py-1.5 pr-4 text-left font-normal">
                {row.label}
              </th>
              <td className="py-1.5 pr-4 whitespace-nowrap">{amount(averages[index]?.value, row.unit, row.digits)}</td>
              <td className="py-1.5 text-xs text-muted">
                {averages[index]?.missing.length ? words.missing(averages[index].missing.join(', ')) : ''}
              </td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="text-xs text-muted">{words.hint}</p>
    </section>
  )
}
