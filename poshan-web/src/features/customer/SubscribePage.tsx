import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type ReactNode, useState } from 'react'
import { Navigate, useNavigate, useSearchParams } from 'react-router'
import { AcceptTerms } from '@/components/legal/AcceptTerms'
import { useAllergens, useMarkedName } from '@/components/market/food'
import { MarketScope } from '@/components/market/MarketScope'
import { useFormats, useMarket } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { StatusMessage } from '@/components/ui/status-message'
import {
  fetchPlan,
  fetchStartWeeks,
  fetchSubscriptions,
  type Order,
  type Plan,
  type Preview,
  previewOrder,
  startWeeksKey,
  subscribe,
  subscriptionsKey,
} from './api'
import { chosenPlan } from './chosenPlan'
import { CustomerShell } from './CustomerShell'
import { date, weekdayAndDate } from '@/components/words/format'
import { goToBank } from './payment'
import { type PaymentMethod, PaymentMethods } from './PaymentMethods'
import { card, Checkbox, Facts, input, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { text } from './text'
import { CATEGORY, keysOf, listed, REASON, WEEKDAY, type Weekday, WINDOW } from '@/components/words/words'

const words = text.order
type Cell = Preview['cells'][number]
const LEAVE_OUT = 'leave-out'

const weekdayOf = (cell: Cell) =>
  keysOf(WEEKDAY)[(new Date(`${cell.date}T00:00:00Z`).getUTCDay() + 6) % 7] as Weekday

export function SubscribePage() {
  const planId = useSearchParams()[0].get('plan') ?? ''
  const plan = useQuery({ queryKey: ['plan', planId], queryFn: ({ signal }) => fetchPlan(planId, signal) })
  const weeks = useQuery({ queryKey: startWeeksKey, queryFn: ({ signal }) => fetchStartWeeks(signal) })
  const subscriptions = useQuery({ queryKey: subscriptionsKey, queryFn: ({ signal }) => fetchSubscriptions(signal) })

  return (
    <CustomerShell>
      <Loaded query={subscriptions}>
        {(all) =>
          all.some((subscription) => subscription.status !== 'ENDED') ? (
            <StatusMessage
              title={words.already}
              action={<TextLink to="/subscription">{text.subscription.title}</TextLink>}
            />
          ) : (
            <Loaded query={plan}>
              {(chosen) => (
                <Loaded query={weeks}>
                  {(open) => {
                    const possible = open.filter((week) => week >= chosen.firstWeek)
                    if (open.length === 0) {
                      // Nobody knows yet where to deliver.
                      return <Navigate to="/start" replace />
                    }
                    return possible.length === 0 ? (
                      <StatusMessage title={words.notYet(date(chosen.firstWeek))} />
                    ) : (
                      <MarketScope code={chosen.market}>
                        <OrderForm plan={chosen} weeks={possible} />
                      </MarketScope>
                    )
                  }}
                </Loaded>
              )}
            </Loaded>
          )
        }
      </Loaded>
    </CustomerShell>
  )
}

const toggled = <T,>(list: readonly T[], item: T) =>
  list.includes(item) ? list.filter((other) => other !== item) : [...list, item]

function OrderForm({ plan, weeks }: { plan: Plan; weeks: string[] }) {
  const { moment, money } = useFormats()
  const market = useMarket()
  const { paymentNoticeHours } = market
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const planDays = keysOf(WEEKDAY).filter((day) => plan.slots.some((slot) => slot.weekday === day))
  const [wanted, setWanted] = useState<Order>({
    planId: plan.planId,
    categories: plan.categories,
    days: planDays,
    windows: ['EVENING_BEFORE'],
    portions: 1,
    startWeek: weeks[0] ?? '',
    choices: [],
  })
  const [method, setMethod] = useState<PaymentMethod>('test-card')
  /** The version of the terms that was ticked. Other terms need another tick. */
  const [accepted, setAccepted] = useState<string>()
  // The chosen week can be fixed while the customer is still deciding; the next one takes its place.
  const missedWeek = weeks.includes(wanted.startWeek) ? null : wanted.startWeek
  const order = missedWeek ? { ...wanted, startWeek: weeks[0] ?? '' } : wanted
  const missing =
    order.categories.length === 0
      ? words.noCategory
      : order.days.length === 0
        ? words.noDay
        : order.windows.length === 0
          ? words.noWindow
          : null

  const preview = useQuery({
    queryKey: ['preview', order],
    queryFn: ({ signal }) => previewOrder(order, signal),
    enabled: missing === null,
    placeholderData: keepPreviousData,
  })
  const pay = useMutation({
    mutationFn: (shownTotalCents: number) =>
      subscribe({ order, shownTotalCents, paymentMethod: method, ...(accepted ? { acceptedTerms: accepted } : {}) }),
    onSuccess: async (created) => {
      chosenPlan.clear()
      if (!goToBank(created)) {
        await queryClient.invalidateQueries({ queryKey: subscriptionsKey })
        void navigate('/subscription')
      }
    },
    // The price, the week or the order itself may be different now, so everything shown is asked for again.
    onError: () =>
      Promise.all([startWeeksKey, ['preview'], subscriptionsKey].map((queryKey) => queryClient.invalidateQueries({ queryKey }))),
  })

  const change = (part: Partial<Order>) => {
    pay.reset()
    setWanted((current) => ({ ...current, ...part }))
  }
  const choose = (cells: Cell[], mealId: string | null) =>
    change({
      choices: [
        ...order.choices.filter(
          (choice) => !cells.some((cell) => weekdayOf(cell) === choice.weekday && cell.category === choice.category),
        ),
        ...cells.map((cell) => ({ weekday: weekdayOf(cell), category: cell.category, mealId })),
      ],
    })

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-semibold">{words.title}</h1>
        <p className="text-muted">{plan.name}</p>
      </div>
      <div className="grid gap-6 md:grid-cols-2">
        <Options legend={text.plan.categories}>
          {keysOf(CATEGORY)
            .filter((category) => plan.categories.includes(category))
            .map((category) => (
              <Checkbox
                key={category}
                label={CATEGORY[category]}
                checked={order.categories.includes(category)}
                onChange={() => change({ categories: toggled(order.categories, category) })}
              />
            ))}
        </Options>
        <Options legend={words.days}>
          <div className="grid grid-cols-2">
            {planDays.map((day) => (
              <Checkbox
                key={day}
                label={WEEKDAY[day]}
                checked={order.days.includes(day)}
                onChange={() => change({ days: toggled(order.days, day) })}
              />
            ))}
          </div>
        </Options>
        <Options legend={words.windows}>
          <p className="text-xs text-muted">{words.windowsHint}</p>
          {keysOf(WINDOW).map((window) => (
            <Checkbox
              key={window}
              label={WINDOW[window]}
              checked={order.windows.includes(window)}
              onChange={() => change({ windows: toggled(order.windows, window) })}
            />
          ))}
        </Options>
        <div className={`${card} space-y-4`}>
          <Choice
            label={words.portions}
            value={String(order.portions)}
            options={Array.from({ length: 10 }, (_, index) => [String(index + 1), String(index + 1)])}
            onChange={(value) => change({ portions: Number(value) })}
          />
          <Choice
            label={words.startWeek}
            value={order.startWeek}
            options={weeks.map((week) => [week, date(week)])}
            onChange={(startWeek) => change({ startWeek })}
          />
        </div>
      </div>
      {missedWeek ? <Notice>{words.weekFixed(date(missedWeek), date(order.startWeek))}</Notice> : null}
      {missing ? (
        <Notice tone="danger">{missing}</Notice>
      ) : (
        <Loaded query={preview}>
          {(shown) => (
            <>
              <Week preview={shown} onChoose={choose} />
              <Price preview={shown} />
              <section className={`${card} space-y-4`}>
                {shown.blockers.length > 0 ? (
                  <Notice tone="danger">
                    {shown.blockers.map((blocker) => (
                      <p key={blocker}>{blocker}</p>
                    ))}
                    <TextLink to="/start">{text.account.finish}</TextLink>
                  </Notice>
                ) : null}
                <PaymentMethods value={method} onChange={setMethod} />
                <p className="text-sm">{words.renewal(moment(shown.cancelBy), paymentNoticeHours)}</p>
                {shown.termsToAccept ? (
                  <AcceptTerms
                    market={market}
                    checked={accepted === shown.termsToAccept}
                    onChange={(event) => setAccepted(event.target.checked ? (shown.termsToAccept ?? undefined) : undefined)}
                  />
                ) : null}
                {pay.isError ? <Notice tone="danger">{pay.error.message}</Notice> : null}
                <Button
                  size="lg"
                  className="w-full sm:w-auto"
                  disabled={
                    !shown.payable ||
                    preview.isFetching ||
                    pay.isPending ||
                    (!!shown.termsToAccept && accepted !== shown.termsToAccept)
                  }
                  onClick={() => pay.mutate(shown.totalCents)}
                >
                  {pay.isPending ? words.paying : words.pay(money(shown.totalCents))}
                </Button>
              </section>
            </>
          )}
        </Loaded>
      )}
    </div>
  )
}

const Options = ({ legend, children }: { legend: string; children: ReactNode }) => (
  <fieldset className={card}>
    <legend className="float-left mb-1 w-full font-medium">{legend}</legend>
    <div className="clear-both">{children}</div>
  </fieldset>
)

function Choice({
  label,
  value,
  options,
  onChange,
}: {
  label: string
  value: string
  options: readonly (readonly [string, string])[]
  onChange: (value: string) => void
}) {
  return (
    <label className="block space-y-1 text-sm font-medium">
      <span>{label}</span>
      <select className={`${input} w-full`} value={value} onChange={(event) => onChange(event.target.value)}>
        {options.map(([key, name]) => (
          <option key={key} value={key}>
            {name}
          </option>
        ))}
      </select>
    </label>
  )
}

function Week({ preview, onChoose }: { preview: Preview; onChoose: (cells: Cell[], mealId: string | null) => void }) {
  const problems = preview.cells.filter((cell) => cell.problem)
  const days = [...new Set(preview.cells.map((cell) => cell.date))].sort()
  return (
    <section aria-label={words.meals} className="space-y-4">
      <h2 className="text-xl font-semibold">{words.meals}</h2>
      {problems.length > 0 ? (
        <Notice tone="danger">
          <p>{words.problems(problems.length)}</p>
          <Button variant="outline" className="text-foreground" onClick={() => onChoose(problems, null)}>
            {words.leaveOutAll}
          </Button>
        </Notice>
      ) : null}
      <div className="grid gap-4 md:grid-cols-2">
        {days.map((day) => (
          <div key={day} className={`${card} space-y-4`}>
            <h3 className="font-semibold">{weekdayAndDate(day)}</h3>
            {keysOf(CATEGORY).flatMap((category) =>
              preview.cells
                .filter((cell) => cell.date === day && cell.category === category)
                .map((cell) => <CellChoice key={category} cell={cell} onChoose={(mealId) => onChoose([cell], mealId)} />),
            )}
          </div>
        ))}
      </div>
    </section>
  )
}

function CellChoice({ cell, onChoose }: { cell: Cell; onChoose: (mealId: string | null) => void }) {
  const { money } = useFormats()
  const allergenNames = useAllergens()
  const markedName = useMarkedName()
  const id = `meal-${cell.date}-${cell.category}`
  const { meal, problem } = cell
  return (
    <div className="space-y-1 text-sm">
      <label htmlFor={id} className="text-xs text-muted">
        {CATEGORY[cell.category]}
        <span className="sr-only">, {weekdayAndDate(cell.date)}</span>
      </label>
      <select
        id={id}
        className={`${input} w-full ${problem ? 'border-danger' : ''}`}
        value={cell.leftOut ? LEAVE_OUT : (meal?.mealId ?? '')}
        aria-invalid={problem ? true : undefined}
        aria-describedby={problem ? `${id}-problem` : undefined}
        onChange={(event) => onChoose(event.target.value === LEAVE_OUT ? null : event.target.value)}
      >
        {meal ? null : <option value="">{words.noMeal}</option>}
        {[...(meal ? [meal] : []), ...cell.swaps].map((option) => (
          <option key={option.mealId} value={option.mealId}>
            {markedName(option)} – {money(option.priceCents)}
          </option>
        ))}
        <option value={LEAVE_OUT}>{words.leaveOut}</option>
      </select>
      {problem ? (
        <p id={`${id}-problem`} className="text-danger">
          {REASON[problem]}
        </p>
      ) : meal && !cell.leftOut ? (
        <p className="text-muted">
          {meal.allergens.length > 0 ? text.meal.contains(listed(allergenNames, meal.allergens)) : text.meal.noneShort}
          {cell.window ? ` · ${WINDOW[cell.window]}` : ''}
        </p>
      ) : null}
    </div>
  )
}

function Price({ preview }: { preview: Preview }) {
  const { money } = useFormats()
  const { taxName } = useMarket()
  return (
    <section aria-label={words.price} className={`${card} space-y-2`}>
      <h2 className="text-xl font-semibold">{words.price}</h2>
      <Facts
        rows={[
          [words.mealsPrice, money(preview.mealsCents)],
          [words.deliveries(preview.deliveries), money(preview.deliveryFeeCents)],
          [words.total, <strong key="total">{money(preview.totalCents)}</strong>],
        ]}
      />
      <p className="text-xs text-muted">
        {preview.taxes.map((tax) => words.tax(taxName, tax.taxPercent, money(tax.taxCents))).join(' ')}
      </p>
    </section>
  )
}
