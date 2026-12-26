import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type ReactNode, useState } from 'react'
import { Link } from 'react-router'
import { declarationText } from '@/components/profile/declaration'
import { Button } from '@/components/ui/button'
import { type Session, sessionQueryKey, useSession } from '@/features/authentication'
import { AddressForm } from './AddressForm'
import {
  type Address,
  addressesKey,
  declareNoAllergy,
  fetchAddresses,
  fetchPlan,
  fetchWishes,
  sendConfirmationAgain,
  type Wishes,
  wishesKey,
} from './api'
import { chosenPlan } from './chosenPlan'
import { CustomerShell } from './CustomerShell'
import { card, Checkbox, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { text } from './text'
import { WishesForm } from './WishesForm'

const words = text.start

/** What the kitchen needs to know before a first order, one question at a time. */
export function StartPage() {
  const state = useSession()
  const wishes = useQuery({ queryKey: wishesKey, queryFn: ({ signal }) => fetchWishes(signal) })
  const addresses = useQuery({ queryKey: addressesKey, queryFn: ({ signal }) => fetchAddresses(signal) })

  return (
    <CustomerShell>
      <div className="space-y-6">
        <h1 className="text-2xl font-semibold">{words.title}</h1>
        <Loaded query={wishes}>
          {(known) => (
            <Loaded query={addresses}>
              {(all) =>
                state.status === 'signed-in' ? (
                  <CurrentStep session={state.session} wishes={known} address={all.at(-1)} />
                ) : null
              }
            </Loaded>
          )}
        </Loaded>
      </div>
    </CustomerShell>
  )
}

function CurrentStep({ session, wishes, address }: { session: Session; wishes: Wishes; address: Address | undefined }) {
  if (!session.emailVerified) {
    return (
      <Step number={1} title={words.email}>
        <ConfirmEmailStep email={session.email} />
      </Step>
    )
  }
  if (!wishes.saved) {
    return (
      <Step number={2} title={text.wishes.title}>
        <WishesForm initial={wishes} />
      </Step>
    )
  }
  if (!wishes.noAllergyConfirmed) {
    return (
      <Step number={3} title={words.allergy}>
        <NoAllergyStep version={session.declarationVersion ?? ''} />
      </Step>
    )
  }
  if (!address?.covered || !address.verified) {
    return (
      <Step number={4} title={text.address.title}>
        {address ? (
          <Notice tone="danger">{address.covered ? text.address.unchecked : text.address.notCovered(address.postcode)}</Notice>
        ) : null}
        <AddressForm initial={address} recipientName={session.displayName} />
      </Step>
    )
  }
  return <Ready />
}

function Step({ number, title, children }: { number: number; title: string; children: ReactNode }) {
  return (
    <section className={`${card} space-y-4`}>
      <div role="status">
        <p className="text-sm text-muted">{words.progress(number, 4)}</p>
        <h2 className="text-xl font-semibold">{title}</h2>
      </div>
      {children}
    </section>
  )
}

function ConfirmEmailStep({ email }: { email: string | null }) {
  const queryClient = useQueryClient()
  const again = useMutation({ mutationFn: sendConfirmationAgain })
  return (
    <>
      <p className="text-sm">
        {words.emailSent} <strong className="break-all">{email}</strong>
      </p>
      <p className="text-sm text-muted">{words.emailHint}</p>
      <div className="flex flex-wrap gap-2">
        <Button onClick={() => void queryClient.invalidateQueries({ queryKey: sessionQueryKey })}>{words.emailDone}</Button>
        <Button variant="outline" onClick={() => again.mutate()} disabled={again.isPending}>
          {words.emailAgain}
        </Button>
      </div>
      {again.isSuccess ? <Notice>{words.emailSentAgain}</Notice> : null}
      {again.isError ? <Notice tone="danger">{again.error.message}</Notice> : null}
    </>
  )
}

function NoAllergyStep({ version }: { version: string }) {
  const queryClient = useQueryClient()
  const [ticked, setTicked] = useState(false)
  const wording = declarationText(version)
  const declare = useMutation({
    mutationFn: () => declareNoAllergy(version),
    onSuccess: () =>
      Promise.all([wishesKey, sessionQueryKey].map((queryKey) => queryClient.invalidateQueries({ queryKey }))),
  })
  if (!wording) {
    return <Notice tone="danger">{text.common.outdatedHint}</Notice>
  }
  return (
    <>
      <p className="text-sm">{words.allergyWhy}</p>
      <Checkbox label={wording} checked={ticked} onChange={(event) => setTicked(event.target.checked)} />
      <p className="text-sm text-muted">{words.allergyElse}</p>
      {declare.isError ? <Notice tone="danger">{declare.error.message}</Notice> : null}
      <Button size="lg" disabled={!ticked || declare.isPending} onClick={() => declare.mutate()}>
        {words.allergyConfirm}
      </Button>
    </>
  )
}

function Ready() {
  const planId = chosenPlan.get()
  const plan = useQuery({
    queryKey: ['plan', planId],
    queryFn: ({ signal }) => fetchPlan(planId ?? '', signal),
    enabled: planId !== null,
  })
  return (
    <section className={`${card} space-y-4`}>
      <h2 className="text-xl font-semibold">{words.ready}</h2>
      <p className="text-sm text-muted">{words.readyHint}</p>
      {plan.data ? (
        <Button asChild size="lg">
          <Link to={`/subscribe?plan=${plan.data.planId}`}>{words.goOn(plan.data.name)}</Link>
        </Button>
      ) : (
        <TextLink to="/discover">{text.home.discover}</TextLink>
      )}
    </section>
  )
}
