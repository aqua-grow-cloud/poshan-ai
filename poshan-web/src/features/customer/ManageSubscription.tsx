import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Button } from '@/components/ui/button'
import {
  cancelSubscription,
  endPause,
  fetchStartWeeks,
  pauseSubscription,
  startWeeksKey,
  type Subscription,
  subscriptionsKey,
  weekKey,
} from './api'
import { date } from '@/components/words/format'
import { usePayment } from './payment'
import { type PaymentMethod, PaymentMethods } from './PaymentMethods'
import { card, input, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { text } from './text'
import { addDays } from './weekDates'

const words = text.manage
type Panel = 'pause' | 'card' | 'cancel'

/** Changes the subscription, then loads everything that depends on it again, also after a refusal. */
function useChange(change: () => Promise<void>) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: change,
    onSettled: () =>
      Promise.all(
        [subscriptionsKey, startWeeksKey, weekKey].map((queryKey) => queryClient.invalidateQueries({ queryKey })),
      ),
  })
}

export function ManageSubscription({ subscription }: { subscription: Subscription }) {
  const [open, setOpen] = useState<Panel | null>(null)
  const { status } = subscription
  const close = () => setOpen(null)
  // The server decides; these are only the offers that make sense in this state.
  const offers: [Panel, string][] = [
    ...(status === 'ACTIVE' ? [['pause', words.pause] as [Panel, string]] : []),
    ...(subscription.payment ? [] : [['card', words.changeCard] as [Panel, string]]),
    ...(subscription.endWeek || status === 'PENDING_PAYMENT' ? [] : [['cancel', words.cancel] as [Panel, string]]),
  ]

  return (
    <section aria-label={words.title} className={`${card} space-y-4`}>
      <h2 className="text-lg font-semibold">{words.title}</h2>
      {status === 'PAUSED' ? <Paused subscription={subscription} /> : null}
      <div className="flex flex-wrap gap-2">
        {offers.map(([panel, label]) => (
          <Button
            key={panel}
            variant="outline"
            aria-expanded={open === panel}
            onClick={() => setOpen(open === panel ? null : panel)}
          >
            {label}
          </Button>
        ))}
      </div>
      {open === 'pause' && status === 'ACTIVE' ? <Pause subscription={subscription} onDone={close} /> : null}
      {open === 'card' ? <ChangeCard subscription={subscription} /> : null}
      {open === 'cancel' ? (
        <Cancel subscription={subscription} onDone={close} />
      ) : null}
      <TextLink to="/account" className="inline-block text-sm">
        {text.allergy.report}
      </TextLink>
    </section>
  )
}

const pausedWeeks = (from: string, until: string) => (
  <p className="text-sm">
    {words.noMeals(date(from), date(addDays(until, -1)))} {words.mealsAgain(date(until))}
  </p>
)

function Paused({ subscription }: { subscription: Subscription }) {
  const resume = useChange(() => endPause(subscription.id))
  return (
    <div className="space-y-3">
      {subscription.pauseFrom && subscription.pauseUntil
        ? pausedWeeks(subscription.pauseFrom, subscription.pauseUntil)
        : null}
      <Button onClick={() => resume.mutate()} disabled={resume.isPending}>
        {words.resume}
      </Button>
      <p className="text-xs text-muted">{words.resumeHint}</p>
      {resume.isError ? <Notice tone="danger">{resume.error.message}</Notice> : null}
    </div>
  )
}

const LONGEST_PAUSE = 8

function Pause({ subscription, onDone }: { subscription: Subscription; onDone: () => void }) {
  const open = useQuery({ queryKey: startWeeksKey, queryFn: ({ signal }) => fetchStartWeeks(signal) })
  const [chosen, setChosen] = useState('')
  const [length, setLength] = useState(1)
  const from = open.data?.includes(chosen) ? chosen : (open.data?.[0] ?? '')
  const until = from ? addDays(from, 7 * length) : ''
  const pause = useChange(() => pauseSubscription(subscription.id, from, until))

  return (
    <div className="space-y-4 rounded-md bg-background p-4">
      <Loaded query={open}>
        {(weeks) => (
          <>
            <label className="block space-y-1 text-sm font-medium">
              <span>{words.pauseFrom}</span>
              <select className={`${input} w-full`} value={from} onChange={(event) => setChosen(event.target.value)}>
                {weeks.map((week) => (
                  <option key={week} value={week}>
                    {date(week)}
                  </option>
                ))}
              </select>
            </label>
            <label className="block space-y-1 text-sm font-medium">
              <span>{words.pauseLength}</span>
              <select
                className={`${input} w-full`}
                value={length}
                onChange={(event) => setLength(Number(event.target.value))}
              >
                {Array.from({ length: LONGEST_PAUSE }, (_, index) => (
                  <option key={index} value={index + 1}>
                    {words.weeks(index + 1)}
                  </option>
                ))}
              </select>
            </label>
            {from ? pausedWeeks(from, until) : null}
            <p className="text-sm">{words.pausePayment}</p>
            {pause.isError ? <Notice tone="danger">{pause.error.message}</Notice> : null}
            <Button disabled={!from || pause.isPending} onClick={() => pause.mutate(undefined, { onSuccess: onDone })}>
              {words.pauseNow}
            </Button>
          </>
        )}
      </Loaded>
    </div>
  )
}

function ChangeCard({ subscription }: { subscription: Subscription }) {
  const [method, setMethod] = useState<PaymentMethod>('test-card')
  const save = usePayment(subscription.id)
  return (
    <div className="space-y-4 rounded-md bg-background p-4">
      <PaymentMethods value={method} onChange={setMethod} />
      {save.isSuccess ? <Notice>{words.cardChanged}</Notice> : null}
      {save.isError ? <Notice tone="danger">{save.error.message}</Notice> : null}
      <Button disabled={save.isPending} onClick={() => save.mutate(method)}>
        {words.useCard}
      </Button>
    </div>
  )
}

function Cancel({ subscription, onDone }: { subscription: Subscription; onDone: () => void }) {
  const open = useQuery({ queryKey: startWeeksKey, queryFn: ({ signal }) => fetchStartWeeks(signal) })
  const cancel = useChange(() => cancelSubscription(subscription.id))
  const end = open.data?.[0]
  return (
    <div className="space-y-3 rounded-md bg-background p-4 text-sm">
      {end ? <p>{words.cancelFrom(date(end))}</p> : null}
      {subscription.status === 'ACTIVE' ? <p className="text-muted">{words.pauseInstead}</p> : null}
      {cancel.isError ? <Notice tone="danger">{cancel.error.message}</Notice> : null}
      <Button disabled={cancel.isPending} onClick={() => cancel.mutate(undefined, { onSuccess: onDone })}>
        {words.cancelNow}
      </Button>
    </div>
  )
}
