import { type FormEvent, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Checkbox, Notice, TextLink } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { QrCode } from '@/components/work/QrCode'
import { ScanField } from '@/components/work/ScanField'
import { useAction } from '@/components/work/useAction'
import { workText } from '@/components/work/words'
import type { MyOrganisation } from '@/services/api/work'
import { confirmReceipt, deliveryKey, type Run, takeBox } from './api'
import { text } from './text'

const words = text.run

/** The driver and the kitchen both scan every box, and both confirm. */
export function Pickup({ organisation, run }: { organisation: MyOrganisation; run: Run }) {
  const changes = [deliveryKey(organisation.id)]
  const [count, setCount] = useState('')
  const [isGood, setIsGood] = useState(false)
  const take = useAction((code: string) => takeBox(organisation.id, run.id, code), changes)
  const confirm = useAction(
    () => confirmReceipt(organisation.id, run.id, { boxes: Number(count), goodCondition: isGood }),
    changes,
  )
  if (!organisation.hygieneConfirmed) {
    return (
      <Notice tone="danger">
        <p>{workText.hygiene}</p>
        <TextLink to={`/work/${organisation.id}`}>{workText.hygieneLink}</TextLink>
      </Notice>
    )
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    confirm.mutate()
  }

  return (
    <>
      <section className={`${card} flex flex-wrap items-center gap-4`}>
        <QrCode value={run.code} className="size-40" />
        <div>
          <p>{words.showCode}</p>
          <p className="font-mono text-2xl font-bold">{run.code}</p>
        </div>
      </section>
      <section className={`${card} space-y-3`}>
        <p className="font-medium">
          {words.have(run.stops.filter((stop) => stop.scannedByDriver).length, run.stops.length)}
        </p>
        <ScanField label={words.scanBox} onScan={(code) => take.mutate(code)} />
        <Failure of={take} />
      </section>
      {run.driverConfirmed ? (
        <Notice>{words.confirmed}</Notice>
      ) : (
        <form onSubmit={submit} className={`${card} space-y-3`}>
          <Field
            label={words.count}
            type="number"
            inputMode="numeric"
            min={1}
            required
            value={count}
            onChange={(event) => setCount(event.target.value)}
          />
          <Checkbox label={words.condition} checked={isGood} onChange={(event) => setIsGood(event.target.checked)} />
          <p className="text-sm text-muted">{words.missing}</p>
          <Failure of={confirm} />
          <Button type="submit" size="lg" disabled={confirm.isPending || !isGood}>
            {words.confirm}
          </Button>
        </form>
      )}
    </>
  )
}
