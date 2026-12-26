import { useQuery } from '@tanstack/react-query'
import { useNavigate, useParams } from 'react-router'
import { DietMark } from '@/components/market/DietMark'
import { useAllergens, useMarkedName } from '@/components/market/food'
import { useFormats, useMarket } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { useSession } from '@/features/authentication'
import { fetchPlan, type Plan } from './api'
import { chosenPlan } from './chosenPlan'
import { CustomerShell } from './CustomerShell'
import { amount, date, NUTRIENTS } from '@/components/words/format'
import { card, Facts, Loaded, TextLink } from '@/components/ui/parts'
import { text } from './text'
import { CATEGORY, DIET, keysOf, listed, WEEKDAY } from '@/components/words/words'

export function CustomerPlanPage() {
  const { planId = '' } = useParams()
  const plan = useQuery({ queryKey: ['plan', planId], queryFn: ({ signal }) => fetchPlan(planId, signal) })

  return (
    <CustomerShell>
      <Loaded query={plan}>{(data) => <PlanDetail plan={data} />}</Loaded>
    </CustomerShell>
  )
}

function PlanDetail({ plan }: { plan: Plan }) {
  const { money } = useFormats(plan.market)
  const { taxName } = useMarket(plan.market)
  const navigate = useNavigate()
  const signedIn = useSession().status === 'signed-in'
  const choose = () => {
    chosenPlan.set(plan.planId)
    void navigate(signedIn ? `/subscribe?plan=${plan.planId}` : '/sign-up')
  }
  const weeks = [...new Set(plan.slots.map((slot) => slot.week))].sort((a, b) => a - b)
  return (
    <div className="space-y-8">
      <div className="space-y-3">
        <h1 className="text-2xl font-semibold">{plan.name}</h1>
        <p className="max-w-2xl text-muted">{plan.description}</p>
        <Facts
          rows={[
            [text.plan.goal, plan.goal],
            [text.plan.wholeWeek, money(plan.weeklyPriceCents)],
            [text.plan.diet, plan.diet ? DIET[plan.diet] : text.plan.anyDiet],
            [text.plan.by, `${plan.nutritionist.name}${plan.nutritionist.title ? `, ${plan.nutritionist.title}` : ''}`],
            [text.plan.from, date(plan.firstWeek)],
          ]}
        />
        <p className="text-sm text-muted">{text.plan.priceHint(taxName)}</p>
        <Button size="lg" onClick={choose}>
          {text.plan.choose}
        </Button>
      </div>
      {weeks.map((week) => (
        <section key={week} className="space-y-3">
          {weeks.length > 1 ? <h2 className="text-xl font-semibold">{text.plan.week(week)}</h2> : null}
          <div className="grid gap-4 md:grid-cols-2">
            {keysOf(WEEKDAY).map((weekday) => (
              <PlanDay key={weekday} plan={plan} week={week} weekday={weekday} />
            ))}
          </div>
        </section>
      ))}
    </div>
  )
}

function PlanDay({ plan, week, weekday }: { plan: Plan; week: number; weekday: Plan['slots'][number]['weekday'] }) {
  const { money } = useFormats(plan.market)
  const allergenNames = useAllergens(plan.market)
  const markedName = useMarkedName(plan.market)
  const slots = plan.slots.filter((slot) => slot.week === week && slot.weekday === weekday)
  if (slots.length === 0) {
    return null
  }
  const mealOf = (mealId: string) => plan.meals.find((meal) => meal.mealId === mealId)
  const nutrition = plan.dailyNutrition.find((day) => day.week === week && day.weekday === weekday)
  const headingId = `day-${week}-${weekday}`

  return (
    <section aria-labelledby={headingId} className={`${card} space-y-3`}>
      <h3 id={headingId} className="font-semibold">
        {WEEKDAY[weekday]}
      </h3>
      <ul className="space-y-3">
        {keysOf(CATEGORY).map((category) => {
          const cell = slots.filter((slot) => slot.category === category).sort((a, b) => a.option - b.option)
          const [meal, ...swaps] = cell.map((slot) => mealOf(slot.mealId)).filter((found) => found !== undefined)
          return meal ? (
            <li key={category} className="text-sm">
              <p className="text-xs text-muted">{CATEGORY[category]}</p>
              <p className="flex justify-between gap-4">
                <span className="flex items-start gap-2">
                  <DietMark diets={meal.diets} market={plan.market} className="mt-0.5 size-4" />
                  <TextLink to={`/discover/meals/${meal.mealId}`}>{meal.name}</TextLink>
                </span>
                <span>{money(meal.priceCents)}</span>
              </p>
              <p className="text-muted">
                {meal.allergens.length > 0 ? text.meal.contains(listed(allergenNames, meal.allergens)) : text.meal.noneShort}
              </p>
              {swaps.length > 0 ? (
                <p className="text-muted">{text.plan.swaps(swaps.map(markedName).join(', '))}</p>
              ) : null}
            </li>
          ) : null
        })}
      </ul>
      {nutrition ? (
        <p className="border-t border-border pt-3 text-xs text-muted">
          {text.plan.dayTotal}{' '}
          {NUTRIENTS.map((row) =>
            nutrition.missing.includes(row.id)
              ? `${row.label}: ${text.common.notAvailable}`
              : `${row.label}: ${amount(nutrition.total[row.key], row.unit)}`,
          ).join(' · ')}
        </p>
      ) : null}
    </section>
  )
}
