import { useMutation, useQueryClient } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useMyFamily } from '@/components/families/useMyFamily'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { renameAccount, type Session, sessionQueryKey, useSession } from '@/features/authentication'
import { AccountTabs } from './AccountTabs'

const cardClass = 'max-w-md space-y-4 rounded-xl border border-border bg-surface p-5 text-sm'

/** Who you are: your name (editable), your login email, what you agreed to, and your family. */
export function AccountProfilePage() {
  const state = useSession()
  if (state.status !== 'signed-in') {
    return null
  }
  const { session } = state

  return (
    <SignedInShell>
      <AccountTabs />
      <div className="space-y-4">
        <NameForm session={session} />
        <ConsentsCard session={session} />
        <FamilyCard />
      </div>
    </SignedInShell>
  )
}

/** The identity provider keeps one display name; the form splits it at the last space to prefill. */
function splitName(displayName: string | null): { first: string; last: string } {
  const name = (displayName ?? '').trim()
  const cut = name.lastIndexOf(' ')
  return cut < 0 ? { first: name, last: '' } : { first: name.slice(0, cut), last: name.slice(cut + 1) }
}

function NameForm({ session }: { session: Session }) {
  const queryClient = useQueryClient()
  const initial = splitName(session.displayName)
  const [firstName, setFirstName] = useState(initial.first)
  const [lastName, setLastName] = useState(initial.last)
  const save = useMutation({
    mutationFn: renameAccount,
    onSuccess: (saved) => queryClient.setQueryData(sessionQueryKey, saved),
  })

  const submit = (event: FormEvent) => {
    event.preventDefault()
    if (firstName.trim() && lastName.trim()) {
      save.mutate({ firstName: firstName.trim(), lastName: lastName.trim() })
    }
  }

  return (
    <form onSubmit={submit} className={cardClass} aria-label="Your details">
      <div className="grid grid-cols-2 gap-3">
        <Field label="First name" value={firstName} maxLength={100} onChange={(e) => setFirstName(e.target.value)} />
        <Field label="Last name" value={lastName} maxLength={100} onChange={(e) => setLastName(e.target.value)} />
      </div>
      <div>
        <p className="text-muted">Email</p>
        <p className="font-medium">{session.email ?? '—'}</p>
        <p className="mt-1 text-xs text-muted">Your email is your login. It can't be changed during the pilot.</p>
      </div>
      {save.isError ? (
        <p role="alert" className="text-sm text-danger">
          {save.error.message}
        </p>
      ) : null}
      {save.isSuccess ? <p role="status">Name saved.</p> : null}
      <Button type="submit" disabled={save.isPending || !firstName.trim() || !lastName.trim()}>
        Save changes
      </Button>
    </form>
  )
}

function ConsentsCard({ session }: { session: Session }) {
  const declaredAt = session.noAllergyDeclaredAt ? new Date(session.noAllergyDeclaredAt) : null
  return (
    <section className={cardClass} aria-label="Consents">
      <h2 className="text-base font-semibold">Consents</h2>
      <div className="flex items-center justify-between gap-3">
        <span>No food allergies declaration</span>
        <span className="text-muted">
          {declaredAt ? `Accepted ${declaredAt.toLocaleDateString('en-GB', { dateStyle: 'medium' })}` : 'Not given'}
        </span>
      </div>
    </section>
  )
}

function FamilyCard() {
  const family = useMyFamily()
  return (
    <section className={cardClass} aria-label="Your family">
      <h2 className="text-base font-semibold">Your family</h2>
      {family.isPending ? (
        <p className="text-muted">Loading…</p>
      ) : family.isError ? (
        <p role="alert" className="text-danger">
          We could not load your family.
        </p>
      ) : family.data === null ? (
        <p className="text-muted">You are not in a family yet. Ask your family admin for a join link.</p>
      ) : (
        <div className="flex items-center justify-between gap-3">
          <span className="font-medium">{family.data.name}</span>
          <span className="text-muted">{family.data.role === 'FAMILY_ADMIN' ? 'Family admin' : 'Member'}</span>
        </div>
      )}
    </section>
  )
}
