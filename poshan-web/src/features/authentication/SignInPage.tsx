import { AppShell } from '@/components/layout/AppShell'
import { Button } from '@/components/ui/button'
import { redirectTo } from '@/utils/navigation'
import { LOGIN_URL } from './api'

export function SignInPage() {
  return (
    <AppShell>
      <section className="mx-auto flex max-w-md flex-col items-center gap-6 rounded-xl border border-border bg-surface p-8 text-center">
        <div className="space-y-2">
          <h1 className="text-2xl font-semibold">Welcome to Poshan AI</h1>
          <p className="text-sm text-muted">
            Meal planning for your family, built on recipes you can trust. Sign in with the account you were invited
            with.
          </p>
        </div>
        <Button size="lg" onClick={() => redirectTo(LOGIN_URL)}>
          Sign in
        </Button>
        <p className="text-xs text-muted">Poshan AI is invitation-only during the pilot. Ask the platform operator for an invitation.</p>
      </section>
    </AppShell>
  )
}
