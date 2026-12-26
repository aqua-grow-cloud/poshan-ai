import { useSession } from '@/features/authentication'
import { CustomerShell } from './CustomerShell'
import { text } from './text'

export function CustomerAccountPage() {
  const state = useSession()
  if (state.status !== 'signed-in') {
    return null
  }
  const { displayName, email, emailVerified } = state.session
  const rows = [
    [text.account.name, displayName ?? text.account.unknown],
    [text.account.email, email ?? text.account.unknown],
    [text.account.emailStatus, emailVerified ? text.account.confirmed : text.account.notConfirmed],
  ]

  return (
    <CustomerShell>
      <h1 className="text-2xl font-semibold">{text.account.title}</h1>
      <dl className="mt-6 max-w-xl divide-y divide-border rounded-xl border border-border bg-surface px-6">
        {rows.map(([label, value]) => (
          <div key={label} className="py-4">
            <dt className="text-sm text-muted">{label}</dt>
            <dd className="mt-1 break-words">{value}</dd>
          </div>
        ))}
      </dl>
    </CustomerShell>
  )
}
