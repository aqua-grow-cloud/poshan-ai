import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useSearchParams } from 'react-router'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { cn } from '@/utils/cn'
import {
  fetchProblems,
  fetchSubscriptions,
  fetchWeek,
  type ProblemReport,
  problemsKey,
  type Subscription,
  subscriptionsKey,
  type Week,
  weekKey,
} from './api'
import { CustomerShell } from './CustomerShell'
import { date, here, weekdayAndDate } from '@/components/words/format'
import { MealRow } from './MealRow'
import { DayNutrition, WeekNutrition } from './NutritionTotals'
import { card, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { NoSubscription } from './SubscriptionPage'
import { text } from './text'
import { useMealChange } from './useMealChange'
import { addDays, mondayOf } from './weekDates'
import { keysOf, WEEKDAY } from '@/components/words/words'

const words = text.week

export function WeekPage() {
  const subscriptions = useQuery({ queryKey: subscriptionsKey, queryFn: ({ signal }) => fetchSubscriptions(signal) })
  return (
    <CustomerShell>
      <div className="space-y-6">
        <h1 className="text-2xl font-semibold">{words.title}</h1>
        <Loaded query={subscriptions}>
          {(all) => {
            // An ended subscription still has weeks to look at.
            const newest = all.find((subscription) => subscription.status !== 'ENDED') ?? all[0]
            return newest ? <ChosenWeek subscriptions={all} market={newest.market} /> : <NoSubscription />
          }}
        </Loaded>
      </div>
    </CustomerShell>
  )
}

type ChosenWeekProps = { subscriptions: Subscription[]; market: string }

function ChosenWeek({ subscriptions, market }: ChosenWeekProps) {
  const { today } = useFormats(market)
  const [params, setParams] = useSearchParams()
  const current = subscriptions.find((subscription) => subscription.status !== 'ENDED')
  const thisWeek = mondayOf(today())
  // Before the first delivery the first week is the interesting one.
  const usual = current && current.startWeek > thisWeek ? mondayOf(current.startWeek) : thisWeek
  const asked = params.get('week') ?? ''
  const monday = /^\d{4}-\d{2}-\d{2}$/.test(asked) && !Number.isNaN(Date.parse(asked)) ? mondayOf(asked) : usual

  const weeks = useQuery({
    queryKey: [...weekKey, monday],
    queryFn: ({ signal }) => fetchWeek(monday, signal),
    refetchInterval: 60_000,
  })
  const problems = useQuery({ queryKey: problemsKey, queryFn: ({ signal }) => fetchProblems(signal) })
  const go = (days: number) => setParams({ week: addDays(monday, days) })

  return (
    <>
      {current?.payment ? (
        <Notice tone="danger">
          <p>{text.subscription.status[current.status]}.</p>
          <TextLink to="/subscription">{words.payNow}</TextLink>
        </Notice>
      ) : null}
      <div className="flex flex-wrap items-center gap-2">
        <Button variant="outline" onClick={() => go(-7)}>
          {words.before}
        </Button>
        <Button variant="outline" onClick={() => go(7)}>
          {words.after}
        </Button>
        <h2 className="text-lg font-semibold">{words.weekOf(date(monday))}</h2>
        <Button variant="outline" className="sm:ml-auto" onClick={() => void weeks.refetch()} disabled={weeks.isFetching}>
          {words.update}
        </Button>
      </div>
      {weeks.isRefetchError ? <Notice tone="danger">{words.stale(here.time(new Date(weeks.dataUpdatedAt).toISOString()))}</Notice> : null}
      <Loaded query={weeks}>
        {(views) =>
          views.length === 0 ? (
            <p className={`${card} text-sm text-muted`}>{words.empty}</p>
          ) : (
            views.map((view, index) => (
              // Two only when a new subscription starts in the week another one ends; the order is stable.
              <WeekDays key={`${view.week}-${index}`} week={view} problems={problems.data ?? []} />
            ))
          )
        }
      </Loaded>
    </>
  )
}

function WeekDays({ week, problems }: { week: Week; problems: ProblemReport[] }) {
  const days = keysOf(WEEKDAY).map((weekday, index) => ({ weekday, day: addDays(week.week, index) }))
  const { money, moment, today } = useFormats(week.market)
  const now = today()
  const [shownDay, setShownDay] = useState(days.some(({ day }) => day === now) ? now : week.week)
  const skipWholeDay = useMealChange()

  return (
    <div className="space-y-6">
      <div className={`${card} space-y-1 text-sm`}>
        <p className="text-base">
          {words.total} <strong>{money(week.totalCents)}</strong>{' '}
          <span className="text-muted">{words.fee(money(week.deliveryFeeCents))}</span>
        </p>
        <p>{week.changeable ? words.changeUntil(moment(week.lockAt)) : words.fixed(moment(week.lockAt))}</p>
        {week.chargeAt ? <p>{words.chargedOn(money(week.totalCents), moment(week.chargeAt))}</p> : null}
        {week.paid && week.changeable ? <p className="text-muted">{words.paidHint}</p> : null}
      </div>
      {/* On a phone one day at a time; from tablet size on, the whole week. */}
      <div role="group" aria-label={words.chooseDay} className="grid grid-cols-7 gap-1 md:hidden">
        {days.map(({ weekday, day }) => (
          <button
            key={day}
            type="button"
            aria-pressed={day === shownDay}
            aria-label={weekdayAndDate(day)}
            onClick={() => setShownDay(day)}
            className={cn(
              'h-12 rounded-md border text-xs focus-visible:outline-2 focus-visible:outline-primary',
              day === shownDay ? 'border-primary bg-primary text-primary-foreground' : 'border-border bg-surface',
            )}
          >
            {WEEKDAY[weekday].slice(0, 2)}
            <br />
            {Number(day.slice(8))}
          </button>
        ))}
      </div>
      {skipWholeDay.isError ? <Notice tone="danger">{skipWholeDay.error.message}</Notice> : null}
      <div className="grid gap-4 md:grid-cols-2">
        {days.map(({ weekday, day }) => {
          const meals = week.meals.filter((meal) => meal.date === day)
          const planned = meals.filter((meal) => meal.status === 'SCHEDULED')
          return (
            <section
              key={day}
              aria-labelledby={`day-${day}`}
              className={cn(card, 'space-y-4', day !== shownDay && 'hidden md:block')}
            >
              <h3 id={`day-${day}`} className="font-semibold">
                {weekdayAndDate(day)}
              </h3>
              {meals.length === 0 ? <p className="text-sm text-muted">{words.noMeals}</p> : null}
              {meals.map((meal) => (
                <MealRow
                  key={meal.id}
                  meal={meal}
                  week={week}
                  report={problems.find((problem) => problem.customerMealId === meal.id)}
                />
              ))}
              {week.changeable && planned[0] && planned.length > 1 ? (
                <Button
                  variant="outline"
                  disabled={skipWholeDay.isPending}
                  onClick={() => skipWholeDay.mutate({ kind: 'skip-day', mealId: planned[0]?.id ?? '' })}
                >
                  {words.skipDay(WEEKDAY[weekday])}
                </Button>
              ) : null}
              <DayNutrition meals={meals} />
            </section>
          )
        })}
      </div>
      <WeekNutrition meals={week.meals} />
    </div>
  )
}
