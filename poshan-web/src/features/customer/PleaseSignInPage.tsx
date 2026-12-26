import { SignInButton } from '@/features/authentication'
import { CustomerShell } from './CustomerShell'
import { TextLink } from '@/components/ui/parts'
import { text } from './text'

export function PleaseSignInPage() {
  return (
    <CustomerShell>
      <section className="mx-auto max-w-md space-y-4 rounded-xl border border-border bg-surface p-8 text-center">
        <h1 className="text-2xl font-semibold">{text.signIn.title}</h1>
        <p className="text-sm text-muted">{text.signIn.body}</p>
        <SignInButton size="lg" />
        <p className="text-sm">
          <TextLink to="/sign-up">{text.signIn.create}</TextLink>
        </p>
      </section>
    </CustomerShell>
  )
}
