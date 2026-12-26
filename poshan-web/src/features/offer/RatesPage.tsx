import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Loaded } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { StaffShell } from '@/components/work/StaffShell'
import { useAction } from '@/components/work/useAction'
import { date } from '@/components/words/format'
import { fetchRates, type Partner, partners, type RateKind, ratesKey, setRate } from './api'
import { cents } from '@/components/words/cents'
import { text } from './text'

const words = text.rates
/** What each kind of partner is paid for. */
const KIND: Record<Partner['type'], RateKind> = {
  KITCHEN: 'PORTION_COOKED',
  DELIVERY: 'BOX_DELIVERED',
  NUTRITIONIST: 'PORTION_CONTENT',
}

export function RatesPage() {
  return (
    <StaffShell needs="FINANCE">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <p className="max-w-2xl text-sm text-muted">{words.intro}</p>
      <Partners />
    </StaffShell>
  )
}

function Partners() {
  const list = useQuery(partners)
  const [chosen, setChosen] = useState('')
  return (
    <Loaded query={list}>
      {(items) => {
        const partner = items.find((item) => item.id === chosen)
        return (
          <>
            <div className="max-w-md">
              <SelectField
                label={words.partner}
                value={chosen}
                onChange={(event) => setChosen(event.target.value)}
                options={[['', words.choose], ...items.map((item) => [item.id, item.name] as const)]}
              />
            </div>
            {partner ? <Rates key={partner.id} partner={partner} /> : null}
          </>
        )
      }}
    </Loaded>
  )
}

function Rates({ partner }: { partner: Partner }) {
  const kind = KIND[partner.type]
  const { currency, money } = useFormats(partner.market)
  const rates = useQuery({ queryKey: ratesKey(partner.id), queryFn: ({ signal }) => fetchRates(partner.id, signal) })
  const [amount, setAmount] = useState('')
  const [validFrom, setValidFrom] = useState('')
  const save = useAction(
    () => setRate(partner.id, { kind, amountCents: cents(amount), validFrom }),
    [ratesKey(partner.id)],
    () => setAmount(''),
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate()
  }

  return (
    <section className={`${card} space-y-4`}>
      <h2 className="text-lg font-semibold">{partner.name}</h2>
      <Loaded query={rates}>
        {(items) =>
          items.length === 0 ? (
            <p className="text-sm">{words.none}</p>
          ) : (
            <ul className="space-y-1 text-sm">
              {items.map((rate, index) => (
                <li key={index}>
                  <strong>{money(rate.amountCents)}</strong> {`${words.kind[rate.kind]}, ${words.since(date(rate.validFrom))}`}
                </li>
              ))}
            </ul>
          )
        }
      </Loaded>
      <form onSubmit={submit} className="flex flex-wrap items-end gap-3">
        <Field
          label={words.amount(currency, words.kind[kind])}
          type="number"
          min={0}
          step="0.01"
          required
          value={amount}
          onChange={(event) => setAmount(event.target.value)}
        />
        <Field
          label={words.from}
          type="date"
          required
          value={validFrom}
          onChange={(event) => setValidFrom(event.target.value)}
        />
        <Button type="submit" disabled={save.isPending}>
          {words.submit}
        </Button>
      </form>
      <Failure of={save} />
    </section>
  )
}
