import { useMutation } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, textButton } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { StaffShell } from '@/components/work/StaffShell'
import { addDays, startOfDay, today } from '@/components/words/days'
import { momentWithYear } from '@/components/words/format'
import { type AuditEntry, searchAudit } from './api'
import { text } from './text'

const words = text.audit
const MOST = 500

/** REFUND_DECIDED is written "Refund decided", and understood either way. */
const actionWords = (action: string) => (action.charAt(0) + action.slice(1).toLowerCase()).replaceAll('_', ' ')
const actionCode = (typed: string) => typed.trim().toUpperCase().replace(/\s+/g, '_')

export function AuditPage() {
  return (
    <StaffShell needs="AUDIT">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <p className="max-w-2xl text-sm text-muted">{words.intro}</p>
      <Search />
    </StaffShell>
  )
}

type Person = { id: string; name: string }

/** Searches only when somebody asks for it, because each search is an entry of its own. */
function Search() {
  const [from, setFrom] = useState(() => addDays(today(), -7))
  const [to, setTo] = useState(today)
  const [action, setAction] = useState('')
  const [record, setRecord] = useState('')
  const [purpose, setPurpose] = useState('')
  const [person, setPerson] = useState<Person | null>(null)
  const search = useMutation({
    mutationFn: () =>
      searchAudit({
        from: from && startOfDay(from),
        // The server leaves out the moment "to"; people mean the whole day.
        to: to && startOfDay(addDays(to, 1)),
        action: actionCode(action),
        targetId: record.trim(),
        actorUserId: person?.id ?? '',
        purpose: purpose.trim(),
      }),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    search.mutate()
  }

  return (
    <>
      <form onSubmit={submit} className={`${card} space-y-4 text-sm`}>
        <div className="grid gap-3 sm:grid-cols-2">
          <Field label={words.from} type="date" value={from} onChange={(event) => setFrom(event.target.value)} />
          <Field label={words.to} type="date" value={to} onChange={(event) => setTo(event.target.value)} />
          <Field
            label={words.action}
            hint={words.actionHint}
            value={action}
            onChange={(event) => setAction(event.target.value)}
          />
          <Field
            label={words.record}
            hint={words.recordHint}
            value={record}
            onChange={(event) => setRecord(event.target.value)}
          />
          <Field
            label={words.purpose}
            hint={words.purposeHint}
            maxLength={500}
            required={person !== null}
            value={purpose}
            onChange={(event) => setPurpose(event.target.value)}
          />
        </div>
        {person ? (
          <p className="flex flex-wrap items-center gap-3">
            <strong>{words.person(person.name)}</strong>
            <Button variant="outline" onClick={() => setPerson(null)}>
              {words.everybody}
            </Button>
          </p>
        ) : null}
        <Button type="submit" disabled={search.isPending}>
          {words.search}
        </Button>
        <Failure of={search} />
      </form>
      {search.data ? <Entries entries={search.data} onPerson={setPerson} onRecord={setRecord} /> : null}
    </>
  )
}

type EntriesProps = {
  entries: AuditEntry[]
  onPerson: (person: Person) => void
  onRecord: (targetId: string) => void
}

function Entries({ entries, onPerson, onRecord }: EntriesProps) {
  if (entries.length === 0) {
    return <p className="text-sm">{words.none}</p>
  }
  return (
    <section className={`${card} space-y-2`}>
      {entries.length >= MOST ? <p className="text-sm font-medium">{words.latest}</p> : null}
      <ul className="divide-y divide-border text-sm">
        {/* The newest first: that is what people look for. */}
        {entries.toReversed().map(({ id, occurredAt, action, actorUserId, actor, targetType, targetId, details }) => (
          <li key={id} className="grid gap-x-6 gap-y-1 py-2 sm:grid-cols-[12rem_12rem_1fr]">
            <span className="text-muted">{momentWithYear(occurredAt)}</span>
            {actorUserId ? (
              <span>
                <button
                  type="button"
                  className={textButton}
                  onClick={() => onPerson({ id: actorUserId, name: actor ?? words.unknown })}
                >
                  {actor ?? words.unknown}
                </button>
              </span>
            ) : (
              <span>{words.system}</span>
            )}
            <span className="min-w-0 break-words">
              <span className="font-medium">{actionWords(action)}</span>
              {Object.entries(details).map(([name, value]) => (
                <span key={name} className="block text-muted">{`${name}: ${value}`}</span>
              ))}
              {targetId ? (
                <button
                  type="button"
                  title={words.follow}
                  className="block text-left text-xs text-muted underline underline-offset-4"
                  onClick={() => onRecord(targetId)}
                >
                  {`${targetType.replaceAll('_', ' ')} ${targetId}`}
                </button>
              ) : null}
            </span>
          </li>
        ))}
      </ul>
    </section>
  )
}
