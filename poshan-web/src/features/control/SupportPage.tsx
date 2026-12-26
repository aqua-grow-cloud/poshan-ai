import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Facts, input, Loaded } from '@/components/ui/parts'
import { ConfirmButton } from '@/components/work/ConfirmButton'
import { Failure } from '@/components/work/Failure'
import { StaffShell } from '@/components/work/StaffShell'
import { useAction } from '@/components/work/useAction'
import { momentWithYear } from '@/components/words/format'
import {
  answerComplaint,
  type Cancellation,
  cancellationsKey,
  type Complaint,
  complaintPhoto,
  complaintsKey,
  decideCancellation,
  fetchCancellations,
  fetchComplaints,
} from './api'
import { text } from './text'

const words = text.support
const OTHER = 'other'

/** What customers tell us: something was wrong with a meal, or they want to leave. */
export function SupportPage() {
  return (
    <StaffShell needs="SUPPORT">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <Complaints />
      <Cancellations />
    </StaffShell>
  )
}

function Complaints() {
  const complaints = useQuery({ queryKey: complaintsKey, queryFn: ({ signal }) => fetchComplaints(signal) })
  return (
    <section className="space-y-3">
      <h2 className="text-lg font-semibold">{words.complaints}</h2>
      <Loaded query={complaints}>
        {(items) =>
          items.length === 0 ? (
            <p className="text-sm text-muted">{words.noComplaints}</p>
          ) : (
            items.map((item) => <OneComplaint key={item.id} complaint={item} />)
          )
        }
      </Loaded>
    </section>
  )
}

function OneComplaint({ complaint }: { complaint: Complaint }) {
  const [share, setShare] = useState('')
  const [percent, setPercent] = useState('')
  const [answer, setAnswer] = useState('')
  const send = useAction(
    () =>
      answerComplaint(complaint.id, {
        refundPercent: Number(share === OTHER ? percent : share),
        answer: answer.trim(),
      }),
    [complaintsKey],
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    send.mutate()
  }

  return (
    <form onSubmit={submit} aria-label={complaint.meal} className={`${card} space-y-3 text-sm`}>
      <div>
        <h3 className="text-base font-semibold">{complaint.meal}</h3>
        <p className="text-muted">{momentWithYear(complaint.createdAt)}</p>
      </div>
      <p className="whitespace-pre-line">{complaint.description}</p>
      {complaint.photoPresent ? (
        <a className="text-primary underline underline-offset-4" href={complaintPhoto(complaint.id)} download>
          {text.photo}
        </a>
      ) : null}
      <div className="grid gap-3 sm:grid-cols-2">
        <SelectField
          id={`${complaint.id}-share`}
          label={words.refund}
          required
          value={share}
          onChange={(event) => setShare(event.target.value)}
          options={words.refunds}
        />
        {share === OTHER ? (
          <Field
            id={`${complaint.id}-percent`}
            label={words.percent}
            type="number"
            min={0}
            max={100}
            step={1}
            required
            value={percent}
            onChange={(event) => setPercent(event.target.value)}
          />
        ) : null}
      </div>
      <p className="text-xs text-muted">{words.secondPerson}</p>
      <div className="space-y-1">
        <label htmlFor={`${complaint.id}-answer`} className="font-medium">
          {words.answer}
        </label>
        <textarea
          id={`${complaint.id}-answer`}
          className={`${input} h-20 w-full py-2`}
          required
          maxLength={1000}
          value={answer}
          onChange={(event) => setAnswer(event.target.value)}
        />
      </div>
      <Button
        type="submit"
        disabled={send.isPending || share === '' || (share === OTHER && percent === '') || answer.trim() === ''}
      >
        {words.send}
      </Button>
      <Failure of={send} />
    </form>
  )
}

function Cancellations() {
  const cancellations = useQuery({ queryKey: cancellationsKey, queryFn: ({ signal }) => fetchCancellations(signal) })
  return (
    <section className="space-y-3">
      <h2 className="text-lg font-semibold">{words.cancellations}</h2>
      <p className="text-sm text-muted">{words.cancellationsHint}</p>
      <Loaded query={cancellations}>
        {(items) =>
          items.length === 0 ? (
            <p className="text-sm text-muted">{words.noCancellations}</p>
          ) : (
            items.map((item) => <OneCancellation key={item.id} cancellation={item} />)
          )
        }
      </Loaded>
    </section>
  )
}

function OneCancellation({ cancellation }: { cancellation: Cancellation }) {
  const { id, name, email, contractNo, receivedAt } = cancellation
  const [right, setRight] = useState('')
  const decide = useAction((contract: string | null) => decideCancellation(id, contract), [cancellationsKey])

  function submit(event: FormEvent) {
    event.preventDefault()
    decide.mutate(right.trim())
  }

  return (
    <form onSubmit={submit} aria-label={name} className={`${card} space-y-3 text-sm`}>
      <div>
        <h3 className="text-base font-semibold">{name}</h3>
        <p className="text-muted">{words.received(momentWithYear(receivedAt))}</p>
      </div>
      <Facts
        rows={[
          [words.email, email],
          [words.given, contractNo],
        ]}
      />
      <Field
        id={`${id}-contract`}
        label={words.contract}
        maxLength={40}
        value={right}
        onChange={(event) => setRight(event.target.value)}
      />
      <div className="flex flex-wrap gap-2">
        <Button type="submit" disabled={decide.isPending || right.trim() === ''}>
          {words.cancel}
        </Button>
        <ConfirmButton
          label={words.noContract}
          confirm={words.noContractConfirm}
          disabled={decide.isPending}
          onConfirm={() => decide.mutate(null)}
        />
      </div>
      <Failure of={decide} />
    </form>
  )
}
