import { SignedInShell } from '@/components/layout/SignedInShell'
import { useSession } from '@/features/authentication'
import { AccountTabs } from './AccountTabs'

/** Who you are, as the identity provider knows you. Editing the name follows in a later change. */
export function AccountProfilePage() {
  const state = useSession()
  if (state.status !== 'signed-in') {
    return null
  }
  const { session } = state

  return (
    <SignedInShell>
      <AccountTabs />
      <dl className="max-w-md space-y-4 rounded-xl border border-border bg-surface p-5 text-sm">
        <div>
          <dt className="text-muted">Name</dt>
          <dd className="font-medium">{session.displayName ?? '—'}</dd>
        </div>
        <div>
          <dt className="text-muted">Email</dt>
          <dd className="font-medium">{session.email ?? '—'}</dd>
          <dd className="mt-1 text-xs text-muted">Your email is your login. It can't be changed during the pilot.</dd>
        </div>
      </dl>
    </SignedInShell>
  )
}
