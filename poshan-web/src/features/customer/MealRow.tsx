import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { DietMark } from '@/components/market/DietMark'
import { useAllergens } from '@/components/market/food'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { fetchSwaps, type ProblemReport, problemsKey, reportProblem, type Week, type WeekMeal } from './api'
import { weekdayAndDate } from '@/components/words/format'
import { isComing } from './nutrition'
import { Loaded, Notice, TextLink } from '@/components/ui/parts'
import { text } from './text'
import { useMealChange } from './useMealChange'
import { addDays } from './weekDates'
import { CATEGORY, listed, MEAL_STATUS, REASON, WINDOW } from '@/components/words/words'

const words = text.week

type MealRowProps = { meal: WeekMeal; week: Week; report: ProblemReport | undefined }

export function MealRow({ meal, week, report }: MealRowProps) {
  const { money } = useFormats(week.market)
  const allergenNames = useAllergens(week.market)
  const [open, setOpen] = useState<'swap' | 'problem' | null>(null)
  const change = useMealChange()
  const planned = week.changeable && meal.status === 'SCHEDULED'
  const skipped =
    week.changeable && meal.status === 'SKIPPED' && meal.reason === 'CUSTOMER' && Boolean(meal.window && meal.details)
  const toggle = (panel: 'swap' | 'problem') => setOpen(open === panel ? null : panel)

  return (
    <article className="space-y-1 border-t border-border pt-3 text-sm first-of-type:border-t-0 first-of-type:pt-0">
      <p className="flex justify-between gap-4 text-xs text-muted">
        <span>
          {CATEGORY[meal.category]}
          {meal.portionNo > 1 ? `, ${words.portion(meal.portionNo)}` : ''}
        </span>
        <span className="flex gap-2">
          {meal.changed ? <strong className="text-foreground">{words.changed}</strong> : null}
          <span>{MEAL_STATUS[meal.status]}</span>
        </span>
      </p>
      <p className="flex justify-between gap-4">
        <span className="flex items-start gap-2">
          {meal.details ? <DietMark diets={meal.details.diets} market={week.market} className="mt-0.5 size-4" /> : null}
          <span className={isComing(meal) ? 'font-medium' : 'text-muted line-through'}>{meal.name}</span>
        </span>
        <span className={isComing(meal) ? undefined : 'text-muted line-through'}>{money(meal.priceCents)}</span>
      </p>
      {meal.reason && !isComing(meal) ? <p>{REASON[meal.reason]}</p> : null}
      {isComing(meal) ? <Delivery meal={meal} market={week.market} /> : null}
      {meal.details ? (
        <p className="text-muted">
          {meal.details.allergens.length > 0
            ? text.meal.contains(listed(allergenNames, meal.details.allergens))
            : text.meal.noneShort}
          {' · '}
          <TextLink to={`/discover/meals/${meal.details.mealId}`}>
            {words.details}
            <span className="sr-only">: {meal.name}</span>
          </TextLink>
        </p>
      ) : null}
      <div className="flex flex-wrap gap-2 pt-1">
        {planned ? (
          <>
            <Button
              variant="outline"
              aria-label={words.skip(meal.name)}
              disabled={change.isPending}
              onClick={() => change.mutate({ kind: 'skip', mealId: meal.id })}
            >
              {words.skipShort}
            </Button>
            <Button
              variant="outline"
              aria-label={words.swap(meal.name)}
              aria-expanded={open === 'swap'}
              onClick={() => toggle('swap')}
            >
              {words.swapShort}
            </Button>
          </>
        ) : null}
        {skipped ? (
          <Button
            variant="outline"
            aria-label={words.takeBack(meal.name)}
            disabled={change.isPending}
            onClick={() => change.mutate({ kind: 'take-back', mealId: meal.id })}
          >
            {words.takeBackShort}
          </Button>
        ) : null}
        {meal.status === 'DELIVERED' && !report ? (
          <Button
            variant="outline"
            aria-label={words.report(meal.name)}
            aria-expanded={open === 'problem'}
            onClick={() => toggle('problem')}
          >
            {words.reportShort}
          </Button>
        ) : null}
      </div>
      {change.isError ? <Notice tone="danger">{change.error.message}</Notice> : null}
      {open === 'swap' && planned ? <Swaps meal={meal} week={week} onDone={() => setOpen(null)} /> : null}
      {open === 'problem' && !report ? <ProblemForm meal={meal} /> : null}
      {report ? (
        <p className="rounded-md bg-background p-3">
          {report.status === 'OPEN' ? words.reported : words.answered(report.answer ?? '', report.refundPercent ?? 0)}
        </p>
      ) : null}
    </article>
  )
}

function Delivery({ meal, market }: { meal: WeekMeal; market: string }) {
  const { time } = useFormats(market)
  const day = meal.window === 'EVENING_BEFORE' ? addDays(meal.date, -1) : meal.date
  const partner = [meal.courier, meal.driver].filter(Boolean).join(', ')
  return (
    <>
      {meal.deliveredAt ? (
        <p>{words.deliveredAt(time(meal.deliveredAt))}</p>
      ) : meal.expectedAt ? (
        <p className="font-medium">{words.expectedAt(time(meal.expectedAt))}</p>
      ) : meal.window && meal.expectedFrom && meal.expectedUntil ? (
        <p>
          {WINDOW[meal.window]}: {weekdayAndDate(day)}, {time(meal.expectedFrom)}–{time(meal.expectedUntil)}
        </p>
      ) : null}
      <p className="text-muted">{words.kitchen(meal.kitchen ?? words.open)}</p>
      <p className="text-muted">{words.courier(partner || words.open)}</p>
      {meal.handoverCode ? (
        <p>
          {words.code} <strong className="text-lg tracking-widest">{meal.handoverCode}</strong>
        </p>
      ) : null}
    </>
  )
}

function Swaps({ meal, week, onDone }: { meal: WeekMeal; week: Week; onDone: () => void }) {
  const { money } = useFormats(week.market)
  const allergenNames = useAllergens(week.market)
  const swaps = useQuery({ queryKey: ['swaps', meal.id], queryFn: ({ signal }) => fetchSwaps(meal.id, signal), staleTime: 0 })
  const change = useMealChange()
  return (
    <div className="space-y-3 rounded-md bg-background p-3">
      <Loaded query={swaps}>
        {(options) =>
          options.length === 0 ? (
            <p>{words.noSwaps}</p>
          ) : (
            <ul className="space-y-3">
              {options.map((option) => (
                <li key={option.mealId} className="space-y-1">
                  <p className="flex justify-between gap-4 font-medium">
                    <span className="flex items-start gap-2">
                      <DietMark diets={option.diets} market={week.market} className="mt-0.5 size-4" />
                      {option.name}
                    </span>
                    <span>{money(option.priceCents)}</span>
                  </p>
                  <p className="text-muted">
                    {option.allergens.length > 0
                      ? text.meal.contains(listed(allergenNames, option.allergens))
                      : text.meal.noneShort}
                  </p>
                  <p>{words.newTotal(money(week.totalCents - meal.priceCents + option.priceCents))}</p>
                  <Button
                    disabled={change.isPending}
                    onClick={() =>
                      change.mutate({ kind: 'swap', mealId: meal.id, wanted: option.mealId }, { onSuccess: onDone })
                    }
                  >
                    {words.take(option.name)}
                  </Button>
                </li>
              ))}
            </ul>
          )
        }
      </Loaded>
      {change.isError ? <Notice tone="danger">{change.error.message}</Notice> : null}
    </div>
  )
}

function ProblemForm({ meal }: { meal: WeekMeal }) {
  const queryClient = useQueryClient()
  const [description, setDescription] = useState('')
  const [photo, setPhoto] = useState<File | null>(null)
  const send = useMutation({
    mutationFn: () => reportProblem(meal.id, description.trim(), photo),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: problemsKey }),
  })
  return (
    <form
      className="space-y-3 rounded-md bg-background p-3"
      onSubmit={(event) => {
        event.preventDefault()
        send.mutate()
      }}
    >
      <label className="block space-y-1 font-medium">
        <span>{words.whatWasWrong}</span>
        <textarea
          required
          maxLength={2000}
          rows={3}
          value={description}
          onChange={(event) => setDescription(event.target.value)}
          className="w-full rounded-md border border-border bg-surface p-3 text-sm font-normal"
        />
      </label>
      <label className="block space-y-1 font-medium">
        <span>{words.photo}</span>
        <input
          type="file"
          accept="image/jpeg,image/png"
          onChange={(event) => setPhoto(event.target.files?.[0] ?? null)}
          className="block w-full text-sm font-normal"
        />
      </label>
      {send.isError ? <Notice tone="danger">{send.error.message}</Notice> : null}
      <Button type="submit" disabled={send.isPending || description.trim() === ''}>
        {words.send}
      </Button>
    </form>
  )
}
