import { useQuery } from '@tanstack/react-query'
import { useFormats } from '@/components/market/useFormats'
import { fetchSubscriptions, type Subscription, subscriptionsKey } from './api'
import { CustomerShell } from './CustomerShell'
import { date } from '@/components/words/format'
import { InvoiceList } from './Invoices'
import { ManageSubscription } from './ManageSubscription'
import { OpenPayment } from './OpenPayment'
import { card, Facts, Loaded, TextLink } from '@/components/ui/parts'
import { text } from './text'
import { addDays } from './weekDates'
import { CATEGORY, listed, WEEKDAY, WINDOW } from '@/components/words/words'

const words = text.subscription

export function SubscriptionPage() {
  const subscriptions = useQuery({ queryKey: subscriptionsKey, queryFn: ({ signal }) => fetchSubscriptions(signal) })
  return (
    <CustomerShell>
      <div className="max-w-2xl space-y-6">
        <h1 className="text-2xl font-semibold">{words.title}</h1>
        <Loaded query={subscriptions}>
          {(all) => {
            const current = all.find((subscription) => subscription.status !== 'ENDED')
            return (
              <>
                {current ? <Current subscription={current} /> : <NoSubscription />}
                {all.length > 0 ? <InvoiceList /> : null}
              </>
            )
          }}
        </Loaded>
      </div>
    </CustomerShell>
  )
}

export function NoSubscription() {
  return (
    <div className={`${card} space-y-3`}>
      <p>{words.none}</p>
      <TextLink to="/discover">{text.home.discover}</TextLink>
    </div>
  )
}

function Current({ subscription }: { subscription: Subscription }) {
  const { moment } = useFormats(subscription.market)
  return (
    <>
      <p role="status" className="text-lg font-medium">
        {words.status[subscription.status]}
      </p>
      {subscription.payment ? <OpenPayment subscription={subscription} /> : null}
      <section aria-label={words.details} className={card}>
        <Facts
          rows={[
            [words.plan, <TextLink key="plan" to={`/discover/plans/${subscription.planId}`}>{subscription.planName}</TextLink>],
            [words.contractNo, subscription.contractNo],
            [text.plan.categories, listed(CATEGORY, subscription.categories)],
            [text.order.days, listed(WEEKDAY, subscription.days)],
            [text.order.windows, listed(WINDOW, subscription.windows)],
            [text.order.portions, subscription.portions],
            [text.order.startWeek, date(subscription.startWeek)],
            ...(subscription.endWeek ? [[words.lastDay, date(addDays(subscription.endWeek, -1))] as const] : []),
            ...(subscription.nextChargedWeek && subscription.nextChargeAt
              ? [[words.nextCharge, words.nextChargeAt(moment(subscription.nextChargeAt), date(subscription.nextChargedWeek))] as const]
              : []),
          ]}
        />
      </section>
      {subscription.status === 'PENDING_PAYMENT' ? null : <ManageSubscription subscription={subscription} />}
    </>
  )
}
