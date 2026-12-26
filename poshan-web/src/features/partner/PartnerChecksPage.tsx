import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Facts, Loaded } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { StaffShell } from '@/components/work/StaffShell'
import { useAction } from '@/components/work/useAction'
import { DOCUMENT, ORGANISATION_TYPE, VERIFICATION_STATUS } from '@/components/work/words'
import { keysOf } from '@/components/words/words'
import {
  checkDocument,
  checksKey,
  decide,
  fetchChecks,
  type PartnerDocument,
  statusSchema,
  type Verification,
  type VerificationStatus,
} from './api'
import { detailRows } from './detailRows'
import { Documents } from './Documents'
import { text } from './text'

const words = text.checks

/** What can be decided from each state. The server refuses everything else. */
const NEXT: Record<VerificationStatus, (keyof typeof words.decisions)[]> = {
  DRAFT: [],
  SUBMITTED: ['APPROVED', 'MORE_NEEDED', 'REJECTED'],
  MORE_NEEDED: [],
  APPROVED: ['SUSPENDED'],
  REJECTED: [],
  SUSPENDED: ['APPROVED'],
}

export function PartnerChecksPage() {
  const [status, setStatus] = useState<VerificationStatus>('SUBMITTED')
  return (
    <StaffShell needs="OPERATIONS">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <div className="max-w-xs">
        <SelectField
          label={words.status}
          value={status}
          onChange={(event) => setStatus(statusSchema.parse(event.target.value))}
          options={keysOf(VERIFICATION_STATUS).map((key) => [key, VERIFICATION_STATUS[key]])}
        />
      </div>
      <Checks status={status} />
    </StaffShell>
  )
}

function Checks({ status }: { status: VerificationStatus }) {
  const checks = useQuery({ queryKey: [...checksKey, status], queryFn: ({ signal }) => fetchChecks(status, signal) })
  return (
    <Loaded query={checks}>
      {(items) =>
        items.length === 0 ? (
          <p className="text-sm text-muted">{words.none}</p>
        ) : (
          items.map((item) => <Check key={item.id} verification={item} />)
        )
      }
    </Loaded>
  )
}

function Check({ verification }: { verification: Verification }) {
  const { organisationName, kitchenName, type, status, reason } = verification
  const name = kitchenName ? `${organisationName}: ${kitchenName}` : organisationName
  return (
    <div role="group" aria-label={name} className={`${card} space-y-4`}>
      <div>
        <h2 className="text-lg font-semibold">{name}</h2>
        <p className="text-sm text-muted">{ORGANISATION_TYPE[type]}</p>
        {reason ? <p className="text-sm">{reason}</p> : null}
      </div>
      <Facts rows={detailRows(verification)} />
      <Documents verification={verification}>
        {(document) => <DocumentCheck verificationId={verification.id} document={document} />}
      </Documents>
      <p className="text-xs text-muted">{words.opening}</p>
      {NEXT[status].length > 0 ? <Decision verification={verification} /> : null}
    </div>
  )
}

function DocumentCheck({ verificationId, document }: { verificationId: string; document: PartnerDocument }) {
  const [validUntil, setValidUntil] = useState(document.validUntil ?? document.expiresOn ?? '')
  const check = useAction(
    (result: 'PASSED' | 'FAILED') =>
      checkDocument(verificationId, document.id, {
        result,
        validUntil: result === 'PASSED' && validUntil ? validUntil : null,
      }),
    [checksKey],
  )
  const name = DOCUMENT[document.type]
  return (
    <>
      <div className="flex flex-wrap items-end gap-3">
        <Field
          id={`${document.id}-until`}
          label={words.validUntil}
          type="date"
          value={validUntil}
          onChange={(event) => setValidUntil(event.target.value)}
        />
        <Button variant="outline" aria-label={words.fineLabel(name)} disabled={check.isPending} onClick={() => check.mutate('PASSED')}>
          {words.fine}
        </Button>
        <Button variant="outline" aria-label={words.badLabel(name)} disabled={check.isPending} onClick={() => check.mutate('FAILED')}>
          {words.bad}
        </Button>
      </div>
      <Failure of={check} />
    </>
  )
}

function Decision({ verification: { id, status } }: { verification: Verification }) {
  const options = NEXT[status]
  const [chosen, setChosen] = useState<(typeof options)[number]>()
  const [reason, setReason] = useState('')
  const decision = chosen ?? options[0]
  const send = useAction((body: Parameters<typeof decide>[1]) => decide(id, body), [checksKey])

  function submit(event: FormEvent) {
    event.preventDefault()
    if (decision) {
      send.mutate({ decision, reason: reason.trim() })
    }
  }

  return (
    <form onSubmit={submit} className="space-y-3 border-t border-border pt-4">
      <div className="grid gap-3 sm:grid-cols-[12rem_1fr]">
        <SelectField
          id={`${id}-decision`}
          label={words.decision}
          value={decision}
          onChange={(event) => setChosen(options.find((option) => option === event.target.value))}
          options={options.map((option) => [option, words.decisions[option]])}
        />
        <Field
          id={`${id}-reason`}
          label={words.reason}
          hint={words.reasonHint}
          required
          maxLength={1000}
          value={reason}
          onChange={(event) => setReason(event.target.value)}
        />
      </div>
      <Failure of={send} />
      <Button type="submit" disabled={send.isPending}>
        {words.decide}
      </Button>
    </form>
  )
}
