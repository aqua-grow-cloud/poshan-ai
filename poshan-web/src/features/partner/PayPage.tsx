import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Loaded, Notice } from '@/components/ui/parts'
import { EarningList } from '@/components/work/EarningList'
import { Failure } from '@/components/work/Failure'
import { OrganisationShell } from '@/components/work/OrganisationShell'
import { StatementLines } from '@/components/work/StatementLines'
import { useAction } from '@/components/work/useAction'
import { STATEMENT_STATUS } from '@/components/work/words'
import { commonText } from '@/components/words/commonText'
import { lastMonths } from '@/components/words/days'
import { date, month as monthName } from '@/components/words/format'
import { disputeEarning, fetchEarnings, fetchStatements, payKey } from './api'
import { text } from './text'

const words = text.pay

/** What an organisation has earned and what it was paid. For owners only. */
export function PayPage() {
  return (
    <OrganisationShell ownerOnly>
      {({ id }) => (
        <>
          <h1 className="text-2xl font-semibold">{words.title}</h1>
          <p className="max-w-2xl text-sm text-muted">{words.intro}</p>
          <Statements organisationId={id} />
          <Work organisationId={id} />
        </>
      )}
    </OrganisationShell>
  )
}

function Statements({ organisationId }: { organisationId: string }) {
  const { money } = useFormats()
  const statements = useQuery({
    queryKey: [...payKey(organisationId), 'statements'],
    queryFn: ({ signal }) => fetchStatements(organisationId, signal),
  })
  return (
    <section className="space-y-3">
      <h2 className="text-lg font-semibold">{words.statements}</h2>
      <Loaded query={statements}>
        {(items) =>
          items.length === 0 ? (
            <p className="text-sm text-muted">{words.noStatements}</p>
          ) : (
            items.map((statement) => (
              <details key={statement.id} className={card}>
                <summary className="cursor-pointer">
                  <strong>{monthName(statement.month)}</strong>
                  <span className="ml-3">{money(statement.totalCents)}</span>
                  <span className="ml-3 text-sm text-muted">{STATEMENT_STATUS[statement.status]}</span>
                </summary>
                {statement.paidOn ? (
                  <p className="mt-3 text-sm">{words.paid(date(statement.paidOn), statement.bankReference ?? '')}</p>
                ) : statement.payable ? null : (
                  <Notice tone="danger">{words.noBank}</Notice>
                )}
                <StatementLines statement={statement} />
              </details>
            ))
          )
        }
      </Loaded>
    </section>
  )
}

function Work({ organisationId }: { organisationId: string }) {
  const { today } = useFormats()
  const months = lastMonths(today(), 12)
  const [month, setMonth] = useState(months[0] ?? '')
  const earnings = useQuery({
    queryKey: [...payKey(organisationId), month],
    queryFn: ({ signal }) => fetchEarnings(organisationId, month, signal),
  })
  return (
    <section className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.work}</h2>
      <div className="max-w-xs">
        <SelectField
          label={words.month}
          value={month}
          onChange={(event) => setMonth(event.target.value)}
          options={months.map((item) => [item, monthName(`${item}-01`)] as const)}
        />
      </div>
      <Loaded query={earnings}>
        {(items) =>
          items.length === 0 ? (
            <p className="text-sm text-muted">{words.none}</p>
          ) : (
            <EarningList earnings={items}>
              {({ id, description, status, answer }) =>
                status === 'OPEN' && !answer ? (
                  <Disagree organisationId={organisationId} earningId={id} about={description} />
                ) : null
              }
            </EarningList>
          )
        }
      </Loaded>
    </section>
  )
}

type DisagreeProps = { organisationId: string; earningId: string; about: string }

function Disagree({ organisationId, earningId, about }: DisagreeProps) {
  const [open, setOpen] = useState(false)
  const [note, setNote] = useState('')
  const send = useAction(() => disputeEarning(organisationId, earningId, note.trim()), [payKey(organisationId)])
  if (!open) {
    return (
      <Button variant="outline" aria-label={`${words.disagree}: ${about}`} onClick={() => setOpen(true)}>
        {words.disagree}
      </Button>
    )
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    send.mutate()
  }

  return (
    <form onSubmit={submit} className="space-y-3">
      <Field
        id={`${earningId}-note`}
        label={words.note}
        required
        maxLength={1000}
        value={note}
        onChange={(event) => setNote(event.target.value)}
      />
      <div className="flex gap-2">
        <Button type="submit" disabled={send.isPending || note.trim() === ''}>
          {words.send}
        </Button>
        <Button variant="outline" onClick={() => setOpen(false)}>
          {commonText.cancel}
        </Button>
      </div>
      <Failure of={send} />
    </form>
  )
}
