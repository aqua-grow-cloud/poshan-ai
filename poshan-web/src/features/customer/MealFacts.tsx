import type { Meal } from './api'
import { amount, NUTRIENTS } from '@/components/words/format'
import { text } from './text'
import { ALLERGEN, listed } from '@/components/words/words'

/** What is in a meal: allergens first, then nutrition and ingredients. */
export function MealFacts({ meal }: { meal: Meal }) {
  return (
    <div className="space-y-6">
      <section aria-label={text.meal.allergens} className="space-y-1">
        <h2 className="font-semibold">{text.meal.allergens}</h2>
        <p className={meal.allergens.length > 0 ? 'font-medium' : undefined}>
          {meal.allergens.length > 0 ? listed(ALLERGEN, meal.allergens) : text.meal.none}
        </p>
        <p className="text-sm text-muted">{text.meal.traces}</p>
      </section>
      <table className="w-full max-w-sm text-sm">
        <caption className="pb-1 text-left text-base font-semibold">{text.meal.nutrition(meal.portionG)}</caption>
        <tbody>
          {NUTRIENTS.map((row) => (
            <tr key={row.key} className="border-t border-border">
              <th scope="row" className="py-1.5 text-left font-normal">
                {row.label}
              </th>
              <td className="py-1.5 text-right">{amount(meal.nutrition?.[row.key], row.unit, row.digits)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <section aria-label={text.meal.ingredients} className="space-y-1">
        <h2 className="font-semibold">{text.meal.ingredients}</h2>
        <p className="text-sm">{meal.ingredients.join(', ')}</p>
      </section>
    </div>
  )
}
