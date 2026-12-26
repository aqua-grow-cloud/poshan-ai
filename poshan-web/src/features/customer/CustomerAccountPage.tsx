import { useQuery } from '@tanstack/react-query'
import { type ReactNode, useState } from 'react'
import { Button } from '@/components/ui/button'
import { useWork } from '@/components/work/useWork'
import { useSession } from '@/features/authentication'
import { AddressForm } from './AddressForm'
import { AllergySection } from './AllergySection'
import { type Address, addressesKey, fetchAddresses, fetchWishes, type Wishes, wishesKey } from './api'
import { CustomerShell } from './CustomerShell'
import { date } from '@/components/words/format'
import { card, Facts, Loaded, TextLink } from '@/components/ui/parts'
import { text } from './text'
import { WishesForm } from './WishesForm'
import { DIET, GOAL, listed } from '@/components/words/words'

export function CustomerAccountPage() {
  const state = useSession()
  const wishes = useQuery({ queryKey: wishesKey, queryFn: ({ signal }) => fetchWishes(signal) })
  const addresses = useQuery({ queryKey: addressesKey, queryFn: ({ signal }) => fetchAddresses(signal) })
  const work = useWork()
  if (state.status !== 'signed-in') {
    return null
  }
  const { displayName, email, emailVerified } = state.session

  return (
    <CustomerShell>
      <div className="max-w-2xl space-y-6">
        <h1 className="text-2xl font-semibold">{text.account.title}</h1>
        <section aria-label={text.account.person} className={card}>
          <Facts
            rows={[
              [text.account.name, displayName ?? text.account.unknown],
              [text.account.email, email ?? text.account.unknown],
              [text.account.emailStatus, emailVerified ? text.account.confirmed : text.account.notConfirmed],
            ]}
          />
          {emailVerified ? null : (
            <TextLink to="/start" className="mt-3 inline-block text-sm">
              {text.account.finish}
            </TextLink>
          )}
        </section>
        {work.data && work.data.organisations.length + work.data.permissions.length > 0 ? (
          <TextLink to="/work" className="inline-block text-sm">
            {text.account.work}
          </TextLink>
        ) : null}
        <TextLink to="/partner/apply" className="block text-sm">
          {text.account.partner}
        </TextLink>
        {emailVerified ? (
          <>
            <Loaded query={wishes}>
              {(data) => (
                <>
                  <WishesSection wishes={data} />
                  <AllergySection wishes={data} />
                </>
              )}
            </Loaded>
            <Loaded query={addresses}>
              {(data) => <AddressSection addresses={data} recipientName={displayName} />}
            </Loaded>
          </>
        ) : null}
      </div>
    </CustomerShell>
  )
}

/** Shows what is saved; the form replaces it while it is being changed. */
function Editable({
  title,
  change,
  hint,
  shown,
  form,
}: {
  title: string
  change: string
  hint: string
  shown: ReactNode
  form: (close: () => void) => ReactNode
}) {
  const [editing, setEditing] = useState(false)
  return (
    <section aria-label={title} className={`${card} space-y-4`}>
      <h2 className="text-lg font-semibold">{title}</h2>
      {editing ? (
        <>
          <p className="text-sm text-muted">{hint}</p>
          {form(() => setEditing(false))}
          <Button variant="outline" onClick={() => setEditing(false)}>
            {text.common.cancel}
          </Button>
        </>
      ) : (
        <>
          {shown}
          <Button variant="outline" onClick={() => setEditing(true)}>
            {change}
          </Button>
        </>
      )}
    </section>
  )
}

function WishesSection({ wishes }: { wishes: Wishes }) {
  return (
    <Editable
      title={text.wishes.title}
      change={text.wishes.change}
      hint={text.wishes.changeHint}
      form={(close) => <WishesForm initial={wishes} onSaved={close} />}
      shown={
        <Facts
          rows={[
            [text.wishes.diet, wishes.diet ? DIET[wishes.diet] : text.wishes.anyDiet],
            [text.wishes.avoid, wishes.excludedIngredients.map((item) => item.name).join(', ') || text.common.nothing],
            [text.wishes.cuisines, wishes.cuisines.join(', ') || text.common.nothing],
            [text.wishes.goals, listed(GOAL, wishes.goals) || text.common.nothing],
          ]}
        />
      }
    />
  )
}

function AddressSection({ addresses, recipientName }: { addresses: Address[]; recipientName: string | null }) {
  const [current, later] = addresses
  const lines = (address: Address) => (
    <address className="text-sm not-italic">
      {address.recipientName}
      {address.lines.map((line) => (
        <span key={line} className="block">
          {line}
        </span>
      ))}
      {address.covered ? null : <span className="block text-danger">{text.address.notCovered(address.postcode)}</span>}
      {address.verified ? null : <span className="block text-danger">{text.address.unchecked}</span>}
    </address>
  )
  return (
    <Editable
      title={text.address.title}
      change={current ? text.address.change : text.address.add}
      hint={current ? text.address.changeHint : ''}
      form={(close) => <AddressForm initial={later ?? current} recipientName={recipientName} onSaved={close} />}
      shown={
        <>
          {current ? lines(current) : <p className="text-sm text-muted">{text.address.none}</p>}
          {later ? (
            <div className="border-t border-border pt-3">
              <p className="text-sm font-medium">{text.address.from(date(later.validFromWeek))}</p>
              {lines(later)}
            </div>
          ) : null}
        </>
      }
    />
  )
}
