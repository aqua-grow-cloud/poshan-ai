import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { useSearchParams } from 'react-router'
import { LegalTextView } from '@/components/legal/LegalTextView'
import { legalWords as words } from '@/components/legal/words'
import { useMarkets } from '@/components/market/useFormats'
import { SelectField } from '@/components/ui/input'
import { Facts, Loaded } from '@/components/ui/parts'
import { type Legal, legalOf } from '@/services/api/legal'
import { CustomerShell } from './CustomerShell'
import { useCountry } from './useCountry'

/**
 * A page about one country: the one in the address, else the visitor's own. A country that is not open yet is shown only
 * when the address names it, so that its texts can be checked beforehand.
 */
function LegalPage({ title, children }: { title: string; children: (legal: Legal) => ReactNode }) {
  const [params, setParams] = useSearchParams()
  const { country: own } = useCountry()
  const country = useMarkets().find(({ code }) => code === params.get('country')) ?? own
  const choices = useMarkets().filter((market) => market.open || market === country)
  const legal = useQuery(legalOf(country.code))
  return (
    <CustomerShell>
      <article className="max-w-2xl space-y-4">
        <h1 className="text-2xl font-semibold">{`${title}: ${country.name}`}</h1>
        {choices.length > 1 ? (
          <div className="max-w-60">
            <SelectField
              label={words.country}
              value={country.code}
              onChange={(event) => setParams({ country: event.target.value }, { replace: true })}
              options={choices.map(({ code, name }) => [code, name])}
            />
          </div>
        ) : null}
        <Loaded query={legal}>{children}</Loaded>
      </article>
    </CustomerShell>
  )
}

export const TermsPage = () => (
  <LegalPage title={words.terms}>{(legal) => <LegalTextView text={legal.customerTerms} />}</LegalPage>
)

export const PrivacyPage = () => (
  <LegalPage title={words.privacy}>{(legal) => <LegalTextView text={legal.privacy} />}</LegalPage>
)

export const CompanyPage = () => (
  <LegalPage title={words.company}>
    {(legal) => (
      <Facts
        rows={[
          [words.seller, legal.seller],
          [words.details, legal.companyDetails],
          [words.customerCare, legal.customerCare],
          [words.complaints, legal.complaintsContact],
        ]}
      />
    )}
  </LegalPage>
)
