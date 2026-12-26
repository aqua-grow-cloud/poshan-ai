import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { ScanField } from '@/components/work/ScanField'
import { useAction } from '@/components/work/useAction'
import { STOP_STATUS } from '@/components/work/words'
import { commonText } from '@/components/words/commonText'
import { keysOf } from '@/components/words/words'
import { deliveryKey, recordContact, type Run, runs, type Stop } from './api'
import { DeliveryShell } from './DeliveryShell'
import { smallPhoto } from './photo'
import { FAILURE, text } from './text'
import { useProve } from './useProofs'

const words = text.stop
const CODE_LENGTH = 4

type AtStop = { organisationId: string; run: Run; stop: Stop }

/** One door: where it is, the proof of the delivery, or why it did not work. */
export function StopPage() {
  const { runId = '', stopId = '' } = useParams()
  return (
    <DeliveryShell>
      {(organisation) => (
        <>
          <TextLink to={`/work/${organisation.id}/runs/${runId}`} className="text-sm">
            {words.back}
          </TextLink>
          <Find organisationId={organisation.id} runId={runId} stopId={stopId} />
        </>
      )}
    </DeliveryShell>
  )
}

function Find({ organisationId, runId, stopId }: { organisationId: string; runId: string; stopId: string }) {
  const list = useQuery(runs(organisationId))
  return (
    <Loaded query={list}>
      {(items) => {
        const run = items.find((item) => item.id === runId)
        const stop = run?.stops.find((item) => item.id === stopId)
        return run && stop ? (
          <Door key={stop.id} organisationId={organisationId} run={run} stop={stop} />
        ) : (
          <Notice>{words.gone}</Notice>
        )
      }}
    </Loaded>
  )
}

function Door({ organisationId, run, stop }: AtStop) {
  const [isFailing, setIsFailing] = useState(false)
  const at = { organisationId, run, stop }
  return (
    <>
      <div>
        <h1 className="text-2xl font-semibold">{words.title(stop.stopNo)}</h1>
        <p className="font-medium">{STOP_STATUS[stop.status]}</p>
      </div>
      <Address stop={stop} />
      {stop.status === 'EN_ROUTE' ? (
        <>
          <Deliver {...at} />
          <Contact {...at} />
          {isFailing ? (
            <Fail {...at} onClose={() => setIsFailing(false)} />
          ) : (
            <Button variant="outline" size="lg" onClick={() => setIsFailing(true)}>
              {words.fail}
            </Button>
          )}
        </>
      ) : null}
      {stop.status === 'COLLECTED' ? <Notice>{words.notStarted}</Notice> : null}
    </>
  )
}

function Address({ stop }: { stop: Stop }) {
  const { address } = stop
  return (
    <section className={`${card} space-y-3`}>
      {address ? (
        <>
          <address className="text-lg not-italic">
            <strong className="block">{address.recipientName}</strong>
            <span className="block">{`${address.street} ${address.houseNumber}`}</span>
            <span className="block">{`${address.postcode} ${address.city}`}</span>
          </address>
          {address.instructions ? (
            <div>
              <h2 className="text-sm text-muted">{words.instructions}</h2>
              <p>{address.instructions}</p>
            </div>
          ) : null}
          {address.phone ? (
            <a className="inline-block py-2 text-primary underline" href={`tel:${address.phone.replaceAll(' ', '')}`}>
              {words.call(address.phone)}
            </a>
          ) : null}
        </>
      ) : (
        <p>{words.noAddress}</p>
      )}
      <p className="text-sm">
        {words.box} <span className="font-mono font-medium">{stop.boxCode}</span>
      </p>
    </section>
  )
}

/** Back to the run once the proof is with the server, or safe on the phone. */
function useProveAndReturn(organisationId: string, runId: string) {
  const navigate = useNavigate()
  return useProve(organisationId, () => void navigate(`/work/${organisationId}/runs/${runId}`))
}

function Deliver({ organisationId, run, stop }: AtStop) {
  const [box, setBox] = useState('')
  const [code, setCode] = useState('')
  const [photo, setPhoto] = useState<File | null>(null)
  const prove = useProveAndReturn(organisationId, run.id)
  const isRight = box === stop.boxCode
  const hasCode = code.length === CODE_LENGTH

  async function submit(event: FormEvent) {
    event.preventDefault()
    prove.mutate({
      organisationId,
      runId: run.id,
      stopId: stop.id,
      kind: 'delivery',
      fields: { boxCode: box, ...(hasCode ? { handoverCode: code } : {}) },
      photo: photo && !hasCode ? await smallPhoto(photo) : null,
    })
  }

  return (
    <section className={`${card} space-y-4`}>
      <ScanField label={words.scan} onScan={setBox} />
      {box ? <Notice tone={isRight ? 'neutral' : 'danger'}>{isRight ? words.right : words.wrong}</Notice> : null}
      <form onSubmit={(event) => void submit(event)} className="space-y-4">
        <Field
          label={words.code}
          inputMode="numeric"
          autoComplete="off"
          maxLength={CODE_LENGTH}
          className="h-12 max-w-40 font-mono text-xl tracking-widest"
          value={code}
          onChange={(event) => setCode(event.target.value.replaceAll(/\D/g, ''))}
        />
        {stop.address?.unattendedAllowed ? (
          <>
            <p className="text-sm">{words.mayLeave}</p>
            <PhotoField label={words.photo} onChange={setPhoto} />
          </>
        ) : null}
        <Failure of={prove} />
        <Button type="submit" size="lg" disabled={prove.isPending || !isRight || (!hasCode && !photo)}>
          {words.delivered}
        </Button>
      </form>
    </section>
  )
}

/** Only after this, and some minutes of waiting, may a driver say that nobody was there. */
function Contact({ organisationId, run, stop }: AtStop) {
  const { time } = useFormats()
  const contact = useAction(() => recordContact(organisationId, run.id, stop.id), [deliveryKey(organisationId)])
  if (stop.contactedAt) {
    return <p className="text-sm">{words.contacted(time(stop.contactedAt))}</p>
  }
  return (
    <>
      <Button variant="outline" size="lg" disabled={contact.isPending} onClick={() => contact.mutate()}>
        {words.contact}
      </Button>
      <Failure of={contact} />
    </>
  )
}

function Fail({ organisationId, run, stop, onClose }: AtStop & { onClose: () => void }) {
  const [reason, setReason] = useState<string>('CUSTOMER_ABSENT')
  const [note, setNote] = useState('')
  const [photo, setPhoto] = useState<File | null>(null)
  const prove = useProveAndReturn(organisationId, run.id)
  const isDamage = reason === 'DAMAGED'

  async function submit(event: FormEvent) {
    event.preventDefault()
    prove.mutate({
      organisationId,
      runId: run.id,
      stopId: stop.id,
      kind: 'failure',
      fields: { reason, note: note.trim() },
      photo: photo ? await smallPhoto(photo) : null,
    })
  }

  return (
    <form onSubmit={(event) => void submit(event)} aria-label={words.fail} className={`${card} space-y-3`}>
      <SelectField
        label={words.why}
        value={reason}
        onChange={(event) => setReason(event.target.value)}
        options={keysOf(FAILURE).map((key) => [key, FAILURE[key]])}
      />
      <Field label={words.note} required maxLength={1000} value={note} onChange={(event) => setNote(event.target.value)} />
      <PhotoField label={isDamage ? words.damage : words.anyPhoto} onChange={setPhoto} />
      <Failure of={prove} />
      <div className="flex flex-wrap gap-2">
        <Button type="submit" size="lg" disabled={prove.isPending || note.trim() === '' || (isDamage && !photo)}>
          {words.record}
        </Button>
        <Button variant="outline" size="lg" onClick={onClose}>
          {commonText.cancel}
        </Button>
      </div>
    </form>
  )
}

/** Opens the camera on a phone, and a file dialog elsewhere. */
const PhotoField = ({ label, onChange }: { label: string; onChange: (photo: File | null) => void }) => (
  <Field
    label={label}
    type="file"
    accept="image/jpeg,image/png"
    capture="environment"
    className="py-1.5"
    onChange={(event) => onChange(event.target.files?.[0] ?? null)}
  />
)
