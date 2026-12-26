import { useQuery } from '@tanstack/react-query'
import { useParams } from 'react-router'
import { DietMark } from '@/components/market/DietMark'
import { useFormatsOf } from '@/components/market/useFormats'
import { fetchMeal } from './api'
import { CustomerShell } from './CustomerShell'
import { MealFacts } from './MealFacts'
import { Facts, Loaded } from '@/components/ui/parts'
import { text } from './text'
import { CATEGORY, DIET, listed } from '@/components/words/words'

export function CustomerMealPage() {
  const { mealId = '' } = useParams()
  const formats = useFormatsOf()
  const meal = useQuery({ queryKey: ['meal', mealId], queryFn: ({ signal }) => fetchMeal(mealId, signal) })

  return (
    <CustomerShell>
      <Loaded query={meal}>
        {(data) => (
          <article className="space-y-6">
            <div className="space-y-3">
              <h1 className="flex items-start gap-3 text-2xl font-semibold">
                <DietMark diets={data.diets} market={data.market} className="mt-1 size-6" />
                {data.name}
              </h1>
              <p className="max-w-2xl text-muted">{data.description}</p>
              <Facts
                rows={[
                  [text.meal.price, <strong key="price">{formats(data.market).money(data.priceCents)}</strong>],
                  [text.meal.category, CATEGORY[data.category]],
                  [text.plan.diet, listed(DIET, data.diets) || text.plan.anyDiet],
                  [text.meal.cuisine, data.cuisine],
                  [text.plan.by, data.nutritionist.name],
                  ...(data.sourceAuthor ? [[text.meal.recipeBy, data.sourceAuthor] as const] : []),
                ]}
              />
            </div>
            <MealFacts meal={data} />
          </article>
        )}
      </Loaded>
    </CustomerShell>
  )
}
