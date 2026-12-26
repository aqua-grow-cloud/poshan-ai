import { useState } from 'react'
import { Button } from '@/components/ui/button'
import type { Subscription } from './api'
import { type PaymentMethod, PaymentMethods } from './PaymentMethods'
import { card, Notice } from '@/components/ui/parts'
import { goToBank, usePayment } from './payment'
import { text } from './text'

/** A payment that has not gone through: what happened, and what the customer can do now. */
export function OpenPayment({ subscription }: { subscription: Subscription }) {
  const [method, setMethod] = useState<PaymentMethod>('test-card')
  const pay = usePayment(subscription.id)
  const status = subscription.payment?.status
  const refused = status === 'DECLINED'
  const atBank = status === 'ACTION_REQUIRED'

  return (
    <section aria-label={text.pay.open} className={`${card} space-y-4`}>
      <h2 className="text-lg font-semibold">
        {refused ? text.pay.refused : atBank ? text.pay.atBank : text.pay.unknown}
      </h2>
      <p className="text-sm">
        {subscription.status === 'PENDING_PAYMENT' ? text.pay.firstWeekHint : text.pay.laterWeekHint}
      </p>
      {refused ? null : (
        <div className="flex flex-wrap gap-2">
          {atBank && subscription.payment?.actionUrl ? (
            <Button onClick={() => goToBank(subscription)}>{text.pay.goToBank}</Button>
          ) : null}
          <Button variant="outline" onClick={() => pay.mutate(null)} disabled={pay.isPending}>
            {atBank ? text.pay.confirmed : text.pay.checkAgain}
          </Button>
        </div>
      )}
      {refused || atBank ? (
        <>
          <PaymentMethods value={method} onChange={setMethod} />
          <Button onClick={() => pay.mutate(method)} disabled={pay.isPending}>
            {text.pay.withThisCard}
          </Button>
        </>
      ) : null}
      {pay.isError ? <Notice tone="danger">{pay.error.message}</Notice> : null}
    </section>
  )
}
