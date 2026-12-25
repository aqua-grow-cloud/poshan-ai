import { SignInButton } from '@/features/authentication'
import { CustomerShell } from './CustomerShell'
import { text } from './text'

function EmptyPage({ title, empty }: { title: string; empty: string }) {
  return (
    <CustomerShell>
      <h1 className="text-2xl font-semibold">{title}</h1>
      <p className="mt-6 rounded-xl border border-dashed border-border bg-surface p-6 text-sm text-muted">{empty}</p>
    </CustomerShell>
  )
}

export const DiscoverPage = () => <EmptyPage {...text.discover} />
export const WeekPage = () => <EmptyPage {...text.week} />
export const SubscriptionPage = () => <EmptyPage {...text.subscription} />

export function PleaseSignInPage() {
  return (
    <CustomerShell>
      <section className="mx-auto max-w-md space-y-4 rounded-xl border border-border bg-surface p-8 text-center">
        <h1 className="text-2xl font-semibold">{text.signIn.title}</h1>
        <p className="text-sm text-muted">{text.signIn.body}</p>
        <SignInButton size="lg" />
      </section>
    </CustomerShell>
  )
}
