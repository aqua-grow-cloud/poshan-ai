import { useQuery } from '@tanstack/react-query'
import { fetchTermsVersion } from './api'
import { CustomerShell } from './CustomerShell'
import { Loaded } from '@/components/ui/parts'
import { customerTerms } from './terms'
import { text } from './text'

export function TermsPage() {
  const terms = useQuery({ queryKey: ['terms-version'], queryFn: ({ signal }) => fetchTermsVersion(signal) })
  return (
    <CustomerShell>
      <article className="max-w-2xl space-y-4">
        <h1 className="text-2xl font-semibold">{text.terms.title}</h1>
        <Loaded query={terms}>
          {(version) => (
            <>
              {(customerTerms(version) ?? [text.common.outdatedHint]).map((paragraph) => (
                <p key={paragraph}>{paragraph}</p>
              ))}
              <p className="text-sm text-muted">{text.terms.version(version)}</p>
            </>
          )}
        </Loaded>
      </article>
    </CustomerShell>
  )
}
