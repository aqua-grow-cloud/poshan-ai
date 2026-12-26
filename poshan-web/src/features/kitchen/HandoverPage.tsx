import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useSearchParams } from 'react-router'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Facts, Loaded, Notice } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { KitchenShell } from '@/components/work/KitchenShell'
import { ScanField } from '@/components/work/ScanField'
import { useAction } from '@/components/work/useAction'
import { confirmHandover, giveOut, type Handover, handover, kitchenKey } from './api'
import { text } from './text'

const words = text.handover
/** The driver scans on their own phone at the same time. */
const LOOK_AGAIN_MS = 5000

/** The kitchen gives boxes to the driver. Both scan every box, and both confirm. */
export function HandoverPage() {
  const [params, setParams] = useSearchParams()
  const run = params.get('run')
  return (
    <KitchenShell>
      {({ organisation, kitchen }) => (
        <>
          <h1 className="text-2xl font-semibold">{words.title}</h1>
          {run ? (
            <>
              <Run key={run} kitchenId={kitchen.id} runCode={run} mayHandOver={organisation.hygieneConfirmed} />
              <Button variant="outline" onClick={() => setParams({})}>
                {words.other}
              </Button>
            </>
          ) : (
            <ScanField label={words.driverCode} onScan={(code) => setParams({ run: code })} />
          )}
        </>
      )}
    </KitchenShell>
  )
}

type RunProps = { kitchenId: string; runCode: string; mayHandOver: boolean }

function Run({ kitchenId, runCode, mayHandOver }: RunProps) {
  const query = useQuery({ ...handover(kitchenId, runCode), refetchInterval: LOOK_AGAIN_MS })
  return (
    <Loaded query={query}>
      {(data) => <Boxes kitchenId={kitchenId} runCode={runCode} mayHandOver={mayHandOver} data={data} />}
    </Loaded>
  )
}

function Boxes({ kitchenId, runCode, mayHandOver, data }: RunProps & { data: Handover }) {
  const { moment } = useFormats()
  const give = useAction((code: string) => giveOut(kitchenId, runCode, code), [kitchenKey(kitchenId)])
  const isOver = data.boxesHandedOver != null
  const isConfirmed = data.kitchenConfirmedAt != null
  return (
    <>
      <section className={card}>
        <Facts
          rows={[
            [words.courier, data.courier],
            [words.driver, data.driver],
            [words.pickup, moment(data.pickupAt)],
            ...(data.confirmedByKitchen && data.kitchenConfirmedAt
              ? ([[words.byKitchen, words.who(data.confirmedByKitchen, moment(data.kitchenConfirmedAt))]] as const)
              : []),
            ...(data.confirmedByDriver && data.driverConfirmedAt
              ? ([[words.byDriverConfirmed, words.who(data.confirmedByDriver, moment(data.driverConfirmedAt))]] as const)
              : []),
          ]}
        />
      </section>
      {isOver ? <Notice>{words.record(data.boxesHandedOver ?? 0, data.celsius ?? null)}</Notice> : null}
      {isConfirmed && !isOver ? <Notice>{words.waitDriver}</Notice> : null}
      {mayHandOver && !isOver ? <ScanField label={words.scanBox} onScan={(code) => give.mutate(code)} /> : null}
      <Failure of={give} />
      <section className={card}>
        <p className="font-medium">
          {words.given(data.boxes.filter((box) => box.scannedByKitchen).length, data.expectedBoxes)}
        </p>
        <ul className="mt-2 divide-y divide-border">
          {data.boxes.map((box) => (
            <li key={box.code} className="flex flex-wrap justify-between gap-x-4 py-2">
              <span className="font-mono font-medium">{box.code}</span>
              <span className={box.scannedByKitchen ? 'text-sm font-medium text-primary' : 'text-sm text-muted'}>{stateOf(box)}</span>
            </li>
          ))}
        </ul>
      </section>
      {mayHandOver && !isOver && !isConfirmed ? <Confirm kitchenId={kitchenId} runCode={runCode} /> : null}
    </>
  )
}

function stateOf({ status, scannedByKitchen, scannedByDriver }: Handover['boxes'][number]) {
  if (status === 'OPEN') {
    return words.notPacked
  }
  const done = [scannedByKitchen ? words.kitchen : null, scannedByDriver ? words.byDriver : null].filter(Boolean)
  return done.join(', ') || words.waiting
}

function Confirm({ kitchenId, runCode }: { kitchenId: string; runCode: string }) {
  const [count, setCount] = useState('')
  const [celsius, setCelsius] = useState('')
  const confirm = useAction(
    () => confirmHandover(kitchenId, runCode, { boxes: Number(count), celsius: Number(celsius) }),
    [kitchenKey(kitchenId)],
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    confirm.mutate()
  }

  return (
    <form onSubmit={submit} className={`${card} space-y-3`}>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field
          label={words.count}
          type="number"
          inputMode="numeric"
          min={1}
          required
          value={count}
          onChange={(event) => setCount(event.target.value)}
        />
        <Field
          label={words.celsius}
          type="number"
          inputMode="decimal"
          step="0.1"
          min={-50}
          required
          value={celsius}
          onChange={(event) => setCelsius(event.target.value)}
        />
      </div>
      <p className="text-sm text-muted">{words.missing}</p>
      <Failure of={confirm} />
      <Button type="submit" size="lg" disabled={confirm.isPending}>
        {words.confirm}
      </Button>
    </form>
  )
}
