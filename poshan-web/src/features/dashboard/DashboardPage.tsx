import { AppShell } from '@/components/layout/AppShell'
import { type Session, SignOutButton, useSession } from '@/features/authentication'

function nameOf(session: Session): string {
  return session.displayName ?? session.email ?? 'there'
}

export function DashboardPage() {
  const state = useSession()
  if (state.status !== 'signed-in') {
    return null
  }
  const { session } = state
  const isOperator = session.roles.includes('PLATFORM_OPERATOR')

  return (
    <AppShell
      account={
        <div className="flex items-center gap-3">
          <div className="hidden text-right text-sm sm:block">
            <p className="font-medium">{nameOf(session)}</p>
            {session.email ? <p className="text-xs text-muted">{session.email}</p> : null}
          </div>
          <SignOutButton />
        </div>
      }
    >
      <section className="space-y-6">
        <div className="space-y-1">
          <h1 className="text-2xl font-semibold">Hello, {nameOf(session)}</h1>
          <p className="text-sm text-muted">
            You are signed in{isOperator ? ' as platform operator' : ''}. This is private to you.
          </p>
        </div>
        <div className="rounded-xl border border-dashed border-border bg-surface p-8 text-center">
          <p className="font-medium">Nothing to show yet</p>
          <p className="mt-1 text-sm text-muted">
            Family groups, recipes and meal plans arrive in the next milestones.
          </p>
        </div>
      </section>
    </AppShell>
  )
}
