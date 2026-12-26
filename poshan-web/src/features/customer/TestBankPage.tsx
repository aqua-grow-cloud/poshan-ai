import { useQuery } from '@tanstack/react-query'
import { useNavigate } from 'react-router'
import { Button } from '@/components/ui/button'
import { fetchSubscriptions, type Subscription, subscriptionsKey } from './api'
import { CustomerShell } from './CustomerShell'
import { usePayment } from './payment'
import { card, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { text } from './text'

/** Where the fake payment provider sends people. A real provider has its own page, and this one goes. */
export function TestBankPage() {
  const subscriptions = useQuery({
    queryKey: subscriptionsKey,
    queryFn: ({ signal }) => fetchSubscriptions(signal),
  })
  return (
    <CustomerShell>
      <section className={`${card} mx-auto max-w-md space-y-4`}>
        <h1 className="text-2xl font-semibold">{text.testBank.title}</h1>
        <p className="text-sm text-muted">{text.testBank.hint}</p>
        <Loaded query={subscriptions}>
          {(all) => {
            const waiting = all.find((subscription) => subscription.payment?.status === 'ACTION_REQUIRED')
            return waiting ? <Confirm subscription={waiting} /> : <p>{text.testBank.nothing}</p>
          }}
        </Loaded>
        <TextLink to="/subscription" className="block text-sm">
          {text.testBank.back}
        </TextLink>
      </section>
    </CustomerShell>
  )
}

function Confirm({ subscription }: { subscription: Subscription }) {
  const navigate = useNavigate()
  const pay = usePayment(subscription.id)
  return (
    <>
      <Button
        size="lg"
        disabled={pay.isPending}
        onClick={() => pay.mutate(null, { onSuccess: () => void navigate('/subscription') })}
      >
        {text.testBank.confirm}
      </Button>
      {pay.isError ? <Notice tone="danger">{pay.error.message}</Notice> : null}
    </>
  )
}
