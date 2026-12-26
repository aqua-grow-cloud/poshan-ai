import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Facts, Loaded, Notice } from '@/components/ui/parts'
import { EarningList } from '@/components/work/EarningList'
import { Failure } from '@/components/work/Failure'
import { StaffShell } from '@/components/work/StaffShell'
import { StatementLines } from '@/components/work/StatementLines'
import { useAction } from '@/components/work/useAction'
import { STATEMENT_STATUS } from '@/components/work/words'
import { cents } from '@/components/words/cents'
import { lastMonths } from '@/components/words/days'
import { here, month as monthName, weekdayAndDate } from '@/components/words/format'
import type { Earning, Statement } from '@/services/api/pay'
import {
  approveStatement,
  decideDispute,
  deduct,
  fetchDisputes,
  fetchPartnerEarnings,
  fetchStatements,
  partners,
  payKey,
  recordPayment,
} from './api'
import { text } from './text'

const words = text.pay

/** What we owe kitchens, delivery companies and nutritionists. */
export function PartnerPayPage() {
  return (
    <StaffShell needs="FINANCE">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <p className="max-w-2xl text-sm text-muted">{words.intro}</p>
      <Statements />
      <Disputes />
      <OnePartner />
    </StaffShell>
  )
}

function Statements() {
  const statements = useQuery({
    queryKey: [...payKey, 'statements'],
    queryFn: ({ signal }) => fetchStatements(signal),
  })
  return (
    <section className="space-y-3">
      <h2 className="text-lg font-semibold">{words.statements}</h2>
      <Loaded query={statements}>
        {(items) =>
          items.length === 0 ? (
            <p className="text-sm text-muted">{words.noStatements}</p>
          ) : (
            items.map((item) => <OneStatement key={item.id} statement={item} />)
          )
        }
      </Loaded>
    </section>
  )
}

function OneStatement({ statement }: { statement: Statement }) {
  const { id, organisation, month, status, market, totalCents, payable } = statement
  const { money } = useFormats(market)
  const approve = useAction(() => approveStatement(id), [payKey])
  const title = `${organisation}, ${monthName(month)}`
  return (
    <div role="group" aria-label={title} className={`${card} space-y-3 text-sm`}>
      <div className="flex flex-wrap justify-between gap-x-4">
        <div>
          <h3 className="text-base font-semibold">{title}</h3>
          <p className="text-muted">{STATEMENT_STATUS[status]}</p>
        </div>
        <p className="text-base font-semibold">{money(totalCents)}</p>
      </div>
      <StatementLines statement={statement} />
      {payable ? null : <Notice tone="danger">{words.noBank}</Notice>}
      {status === 'DRAFT' ? (
        <Button disabled={approve.isPending} onClick={() => approve.mutate()}>
          {words.approve}
        </Button>
      ) : payable ? (
        <Payment statementId={id} market={market} />
      ) : null}
      <Failure of={approve} />
    </div>
  )
}

function Payment({ statementId, market }: { statementId: string; market: string }) {
  const { today } = useFormats(market)
  const [paidOn, setPaidOn] = useState(today)
  const [reference, setReference] = useState('')
  const record = useAction(() => recordPayment(statementId, { paidOn, bankReference: reference.trim() }), [payKey])

  function submit(event: FormEvent) {
    event.preventDefault()
    record.mutate()
  }

  return (
    <form onSubmit={submit} className="space-y-3">
      <div className="grid gap-3 sm:grid-cols-2">
        <Field
          id={`${statementId}-paid`}
          label={words.paidOn}
          type="date"
          max={today()}
          required
          value={paidOn}
          onChange={(event) => setPaidOn(event.target.value)}
        />
        <Field
          id={`${statementId}-reference`}
          label={words.bankReference}
          required
          maxLength={140}
          value={reference}
          onChange={(event) => setReference(event.target.value)}
        />
      </div>
      <Button type="submit" disabled={record.isPending || paidOn === '' || reference.trim() === ''}>
        {words.record}
      </Button>
      <Failure of={record} />
    </form>
  )
}

function Disputes() {
  const disputes = useQuery({ queryKey: [...payKey, 'disputes'], queryFn: ({ signal }) => fetchDisputes(signal) })
  return (
    <section className="space-y-3">
      <h2 className="text-lg font-semibold">{words.disputes}</h2>
      <Loaded query={disputes}>
        {(items) =>
          items.length === 0 ? (
            <p className="text-sm text-muted">{words.noDisputes}</p>
          ) : (
            items.map((item) => <OneDispute key={item.id} earning={item} />)
          )
        }
      </Loaded>
    </section>
  )
}

function OneDispute({ earning }: { earning: Earning }) {
  const { currency, money } = useFormats(earning.market)
  const isDeduction = earning.kind === 'DEDUCTION'
  // A deduction is typed without its minus sign, so that nobody forgets it.
  const [typed, setTyped] = useState((Math.abs(earning.amountCents) / 100).toFixed(2))
  const [answer, setAnswer] = useState('')
  const decide = useAction(
    () => decideDispute(earning.id, isDeduction ? 0 - cents(typed) : cents(typed), answer.trim()),
    [payKey],
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    decide.mutate()
  }

  return (
    <form onSubmit={submit} aria-label={earning.description} className={`${card} space-y-3 text-sm`}>
      <div>
        <h3 className="text-base font-semibold">{earning.organisation}</h3>
        <p className="text-muted">{`${earning.description}, ${weekdayAndDate(earning.day)}`}</p>
      </div>
      <Facts
        rows={[
          [words.was, money(earning.amountCents)],
          [words.says, earning.dispute],
        ]}
      />
      <div className="grid gap-3 sm:grid-cols-2">
        <Field
          id={`${earning.id}-amount`}
          label={(isDeduction ? words.deductAmount : words.amount)(currency)}
          type="number"
          min={0}
          step="0.01"
          required
          value={typed}
          onChange={(event) => setTyped(event.target.value)}
        />
        <Field
          id={`${earning.id}-answer`}
          label={words.answer}
          required
          maxLength={1000}
          value={answer}
          onChange={(event) => setAnswer(event.target.value)}
        />
      </div>
      <Button type="submit" disabled={decide.isPending || typed === '' || answer.trim() === ''}>
        {words.decide}
      </Button>
      <Failure of={decide} />
    </form>
  )
}

function OnePartner() {
  const list = useQuery(partners)
  const months = lastMonths(here.today(), 12)
  const [chosen, setChosen] = useState('')
  const [month, setMonth] = useState(months[0] ?? '')
  const partner = list.data?.find((item) => item.id === chosen)
  return (
    <section className={`${card} space-y-4`}>
      <h2 className="text-lg font-semibold">{words.lines}</h2>
      <Loaded query={list}>
        {(items) => (
          <div className="grid gap-3 sm:grid-cols-2">
            <SelectField
              label={words.partner}
              value={chosen}
              onChange={(event) => setChosen(event.target.value)}
              options={[['', words.choose], ...items.map((item) => [item.id, item.name] as const)]}
            />
            <SelectField
              label={words.month}
              value={month}
              onChange={(event) => setMonth(event.target.value)}
              options={months.map((item) => [item, monthName(`${item}-01`)] as const)}
            />
          </div>
        )}
      </Loaded>
      {partner ? (
        <>
          <Lines partnerId={partner.id} month={month} />
          <Deduction key={partner.id} partnerId={partner.id} market={partner.market} />
        </>
      ) : null}
    </section>
  )
}

function Lines({ partnerId, month }: { partnerId: string; month: string }) {
  const earnings = useQuery({
    queryKey: [...payKey, 'lines', partnerId, month],
    queryFn: ({ signal }) => fetchPartnerEarnings(partnerId, month, signal),
  })
  return (
    <Loaded query={earnings}>
      {(items) =>
        items.length === 0 ? <p className="text-sm text-muted">{words.noLines}</p> : <EarningList earnings={items} />
      }
    </Loaded>
  )
}

function Deduction({ partnerId, market }: { partnerId: string; market: string }) {
  const { currency, today } = useFormats(market)
  const [typed, setTyped] = useState('')
  const [day, setDay] = useState(today)
  const [reason, setReason] = useState('')
  const take = useAction(
    () => deduct(partnerId, { amountCents: cents(typed), day, reason: reason.trim() }),
    [payKey],
    () => {
      setTyped('')
      setReason('')
    },
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    take.mutate()
  }

  return (
    <form onSubmit={submit} aria-label={words.deduct} className="space-y-3 border-t border-border pt-4 text-sm">
      <h3 className="font-semibold">{words.deduct}</h3>
      <p className="text-muted">{words.deductHint}</p>
      <div className="grid gap-3 sm:grid-cols-3">
        <Field
          label={words.deductAmount(currency)}
          type="number"
          min={0.01}
          step="0.01"
          required
          value={typed}
          onChange={(event) => setTyped(event.target.value)}
        />
        <Field label={words.day} type="date" required value={day} onChange={(event) => setDay(event.target.value)} />
        <Field
          label={text.reason}
          required
          maxLength={500}
          value={reason}
          onChange={(event) => setReason(event.target.value)}
        />
      </div>
      <Button type="submit" variant="outline" disabled={take.isPending || typed === '' || day === '' || reason.trim() === ''}>
        {words.take}
      </Button>
      <Failure of={take} />
    </form>
  )
}
