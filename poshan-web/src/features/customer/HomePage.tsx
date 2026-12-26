import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import { CountryChoice } from './CountryChoice'
import { CustomerShell } from './CustomerShell'
import { text } from './text'

/** What the service is and who can order, for people without an account. */
export function HomePage() {
  return (
    <CustomerShell>
      <div className="space-y-10">
        <section className="max-w-2xl space-y-4">
          <h1 className="text-3xl font-semibold text-balance sm:text-4xl">{text.home.title}</h1>
          <p className="text-muted">{text.home.intro}</p>
          <CountryChoice />
          <Button asChild size="lg">
            <Link to="/discover">{text.home.discover}</Link>
          </Button>
        </section>
        <section className="space-y-4">
          <h2 className="text-xl font-semibold">{text.home.stepsTitle}</h2>
          <ol className="grid gap-3 sm:grid-cols-3">
            {text.home.steps.map((step, index) => (
              <li key={step.title} className="rounded-xl border border-border bg-surface p-6">
                <p className="font-medium">
                  {index + 1}. {step.title}
                </p>
                <p className="mt-1 text-sm text-muted">{step.body}</p>
              </li>
            ))}
          </ol>
        </section>
        <section className="max-w-2xl space-y-2">
          <h2 className="text-xl font-semibold">{text.home.whoTitle}</h2>
          <p className="text-muted">{text.home.who}</p>
        </section>
      </div>
    </CustomerShell>
  )
}
