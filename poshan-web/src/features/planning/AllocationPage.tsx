import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Checkbox, Facts, Loaded } from '@/components/ui/parts'
import { AreaWeek } from '@/components/work/AreaWeek'
import { Failure } from '@/components/work/Failure'
import { StaffShell } from '@/components/work/StaffShell'
import { useAction } from '@/components/work/useAction'
import { BATCH_STATUS, workText } from '@/components/work/words'
import { commonText } from '@/components/words/commonText'
import { weekdayAndDate } from '@/components/words/format'
import { CATEGORY } from '@/components/words/words'
import {
  type Allocation,
  allocationKey,
  askKitchens,
  fetchAllocation,
  fetchKitchenOptions,
  moveWork,
  type PlannedBatch,
} from './api'
import { text } from './text'

const words = text.cooking

/** The system suggests a kitchen for every meal; staff check it, change it and ask the kitchens. */
export function AllocationPage() {
  return (
    <StaffShell needs="OPERATIONS">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <AreaWeek>{(areaId, week) => <Week areaId={areaId} week={week} />}</AreaWeek>
    </StaffShell>
  )
}

function Week({ areaId, week }: { areaId: string; week: string }) {
  const allocation = useQuery({
    queryKey: [...allocationKey, areaId, week],
    queryFn: ({ signal }) => fetchAllocation(areaId, week, signal),
  })
  const ask = useAction(() => askKitchens(areaId, week), [allocationKey])
  return (
    <Loaded query={allocation}>
      {(data) => {
        const planned = data.batches.filter((batch) => batch.status === 'PLANNED').length
        return (
          <>
            <Numbers allocation={data} />
            {planned > 0 ? (
              <Button disabled={ask.isPending} onClick={() => ask.mutate()}>
                {words.ask(planned)}
              </Button>
            ) : null}
            <Failure of={ask} />
            {data.batches.length === 0 ? <p className="text-sm">{words.none}</p> : <Days batches={data.batches} />}
          </>
        )
      }}
    </Loaded>
  )
}

function Numbers({ allocation }: { allocation: Allocation }) {
  const { moment } = useFormats()
  return (
    <section aria-label={words.numbers} className={card}>
      <Facts
        rows={[
          [words.allocated, words.of(allocation.allocatedPortions, allocation.confirmedPortions)],
          [words.open, <strong key="open">{allocation.openPortions}</strong>],
          [words.decideBy, moment(allocation.decideBy)],
        ]}
      />
    </section>
  )
}

function Days({ batches }: { batches: PlannedBatch[] }) {
  const days = [...new Set(batches.map((batch) => batch.serviceDate))]
  return days.map((day) => (
    <section key={day} className={card}>
      <h2 className="text-lg font-semibold">{weekdayAndDate(day)}</h2>
      <ul className="mt-2 divide-y divide-border text-sm">
        {batches
          .filter((batch) => batch.serviceDate === day)
          .map((batch) => (
            <Work key={batch.id} batch={batch} />
          ))}
      </ul>
    </section>
  ))
}

const ENDED = new Set<PlannedBatch['status']>(['REJECTED', 'EXPIRED', 'CANCELLED', 'FAILED'])

function Work({ batch }: { batch: PlannedBatch }) {
  const { moment } = useFormats()
  const [isMoving, setIsMoving] = useState(false)
  const mayMove = batch.status === 'PLANNED' || batch.status === 'PROPOSED'
  return (
    <li className="space-y-3 py-3">
      <div className={`flex flex-wrap items-start justify-between gap-x-4 gap-y-2 ${ENDED.has(batch.status) ? 'text-muted' : ''}`}>
        <div>
          <p className="font-medium">{batch.name}</p>
          <p className="text-muted">
            {[CATEGORY[batch.category], text.portions(batch.portions), words.cookOn(weekdayAndDate(batch.productionDate))].join(' · ')}
          </p>
          <p>{batch.kitchen}</p>
          <p className="text-muted">{batch.reason ?? batch.why}</p>
        </div>
        <div className="flex items-start gap-3 sm:text-right">
          <p>
            {batch.held ? <strong className="block text-danger">{workText.stopped}</strong> : null}
            <span className="font-medium">{BATCH_STATUS[batch.status]}</span>
            {batch.status === 'PROPOSED' && batch.respondBy ? (
              <span className="block text-muted">{words.answerBy(moment(batch.respondBy))}</span>
            ) : null}
          </p>
          {mayMove && !isMoving ? (
            <Button variant="outline" aria-label={words.move(batch.name)} onClick={() => setIsMoving(true)}>
              {words.moveShort}
            </Button>
          ) : null}
        </div>
      </div>
      {mayMove && isMoving ? <Move batch={batch} onClose={() => setIsMoving(false)} /> : null}
    </li>
  )
}

function Move({ batch, onClose }: { batch: PlannedBatch; onClose: () => void }) {
  const [kitchenId, setKitchenId] = useState('')
  const [portions, setPortions] = useState(String(batch.portions))
  const [reason, setReason] = useState('')
  const options = useQuery({
    queryKey: [...allocationKey, 'options', batch.id],
    queryFn: ({ signal }) => fetchKitchenOptions(batch.id, signal),
  })
  const move = useAction(
    () => moveWork(batch.id, { kitchenId, portions: Number(portions), reason: reason.trim() }),
    [allocationKey],
    onClose,
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    move.mutate()
  }

  return (
    <form onSubmit={submit} className="space-y-3 rounded-md border border-border p-3">
      <fieldset>
        <legend className="font-medium">{words.toKitchen}</legend>
        <Loaded query={options}>
          {(kitchens) => {
            const others = kitchens.filter((kitchen) => kitchen.kitchenId !== batch.kitchenId)
            return others.length === 0 ? (
              <p>{words.noOther}</p>
            ) : (
              others.map((kitchen) => (
                <Checkbox
                  key={kitchen.kitchenId}
                  type="radio"
                  name={`${batch.id}-kitchen`}
                  disabled={kitchen.brokenRules.length > 0}
                  checked={kitchenId === kitchen.kitchenId}
                  onChange={() => setKitchenId(kitchen.kitchenId)}
                  label={
                    <>
                      {kitchen.name}{' '}
                      <span className="text-muted">
                        {`(${kitchen.brokenRules.join('; ') || words.free(kitchen.freePortions)})`}
                      </span>
                    </>
                  }
                />
              ))
            )
          }}
        </Loaded>
      </fieldset>
      <div className="grid gap-3 sm:grid-cols-2">
        <Field
          id={`${batch.id}-portions`}
          label={words.portions}
          type="number"
          min={1}
          max={batch.portions}
          required
          value={portions}
          onChange={(event) => setPortions(event.target.value)}
        />
        <Field
          id={`${batch.id}-reason`}
          label={words.reason}
          required
          maxLength={500}
          value={reason}
          onChange={(event) => setReason(event.target.value)}
        />
      </div>
      <Failure of={move} />
      <div className="flex gap-2">
        <Button type="submit" disabled={move.isPending || kitchenId === ''}>
          {words.submit}
        </Button>
        <Button variant="outline" onClick={onClose}>
          {commonText.cancel}
        </Button>
      </div>
    </form>
  )
}
