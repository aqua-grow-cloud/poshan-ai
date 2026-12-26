import { useQuery } from '@tanstack/react-query'
import { useFormats, useFormatsOf } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { card, Loaded } from '@/components/ui/parts'
import { ConfirmButton } from '@/components/work/ConfirmButton'
import { Failure } from '@/components/work/Failure'
import { StaffShell } from '@/components/work/StaffShell'
import { useAction } from '@/components/work/useAction'
import { date, here } from '@/components/words/format'
import {
  decideRefund,
  fetchOpenPayments,
  fetchRefunds,
  giveUpPayment,
  openPaymentsKey,
  type Refund,
  refundsKey,
} from './api'
import { text } from './text'

const words = text.refunds

/** Money of customers that needs a decision. Refunds for our own mistakes go out without anybody. */
export function RefundsPage() {
  return (
    <StaffShell needs="FINANCE">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <Refunds />
      <OpenPayments />
    </StaffShell>
  )
}

function Refunds() {
  const refunds = useQuery({ queryKey: refundsKey, queryFn: ({ signal }) => fetchRefunds(signal) })
  return (
    <section className="space-y-3">
      <h2 className="text-lg font-semibold">{words.waiting}</h2>
      <Loaded query={refunds}>
        {(items) =>
          items.length === 0 ? (
            <p className="text-sm text-muted">{words.none}</p>
          ) : (
            items.map((item) => <OneRefund key={item.id} refund={item} />)
          )
        }
      </Loaded>
    </section>
  )
}

function OneRefund({ refund }: { refund: Refund }) {
  const { money } = useFormats(refund.market)
  const decide = useAction((approve: boolean) => decideRefund(refund.id, approve), [refundsKey])
  return (
    <div role="group" aria-label={refund.reason} className={`${card} space-y-3 text-sm`}>
      <div className="flex flex-wrap justify-between gap-x-4">
        <div>
          <p className="font-medium">{refund.reason}</p>
          <p className="text-muted">{words.asked(here.moment(refund.createdAt))}</p>
        </div>
        <p className="text-base font-semibold">{money(refund.amountCents)}</p>
      </div>
      <div className="flex flex-wrap gap-2">
        <Button disabled={decide.isPending} onClick={() => decide.mutate(true)}>
          {words.approve}
        </Button>
        <ConfirmButton
          label={words.refuse}
          confirm={words.refuseConfirm}
          disabled={decide.isPending}
          onConfirm={() => decide.mutate(false)}
        />
      </div>
      <Failure of={decide} />
    </div>
  )
}

function OpenPayments() {
  const formats = useFormatsOf()
  const payments = useQuery({ queryKey: openPaymentsKey, queryFn: ({ signal }) => fetchOpenPayments(signal) })
  const giveUp = useAction(giveUpPayment, [openPaymentsKey])
  return (
    <section className="space-y-3">
      <h2 className="text-lg font-semibold">{words.payments}</h2>
      <Loaded query={payments}>
        {(items) =>
          items.length === 0 ? (
            <p className="text-sm text-muted">{words.noPayments}</p>
          ) : (
            <>
              <p className="max-w-2xl text-sm text-muted">{words.paymentsHint}</p>
              <ul className={`${card} divide-y divide-border text-sm`}>
                {items.map((payment) => (
                  <li key={payment.serviceWeekId} className="flex flex-wrap items-center justify-between gap-3 py-2">
                    <span>
                      {words.week(date(payment.week))}
                      <strong className="ml-3">{formats(payment.market).money(payment.amountCents)}</strong>
                    </span>
                    <ConfirmButton
                      label={words.giveUp}
                      confirm={words.giveUpConfirm}
                      disabled={giveUp.isPending}
                      onConfirm={() => giveUp.mutate(payment.serviceWeekId)}
                    />
                  </li>
                ))}
              </ul>
            </>
          )
        }
      </Loaded>
      <Failure of={giveUp} />
    </section>
  )
}
