import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Checkbox, Loaded, Notice } from '@/components/ui/parts'
import { AreaWeek } from '@/components/work/AreaWeek'
import { Failure } from '@/components/work/Failure'
import { StaffShell } from '@/components/work/StaffShell'
import { useAction } from '@/components/work/useAction'
import { RUN_STATUS, STOP_STATUS } from '@/components/work/words'
import { commonText } from '@/components/words/commonText'
import { weekdayAndDate } from '@/components/words/format'
import { WINDOW } from '@/components/words/words'
import {
  assignCourier,
  confirmRun,
  fetchCouriers,
  fetchRuns,
  moveBox,
  offerRun,
  photoUrl,
  type PlannedRun,
  runsKey,
  takeRunBack,
} from './api'
import { OFFER_STATUS, text } from './text'

const words = text.runs
const NEW_RUN = 'new'

/** The system groups the boxes into runs; staff check them and find a delivery company for each. */
export function RunsPage() {
  return (
    <StaffShell needs="OPERATIONS">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <AreaWeek>{(areaId, week) => <Week areaId={areaId} week={week} />}</AreaWeek>
    </StaffShell>
  )
}

function Week({ areaId, week }: { areaId: string; week: string }) {
  const list = useQuery({
    queryKey: [...runsKey, areaId, week],
    queryFn: ({ signal }) => fetchRuns(areaId, week, signal),
  })
  return (
    <Loaded query={list}>
      {(runs) => {
        if (runs.length === 0) {
          return <p className="text-sm">{words.none}</p>
        }
        return [...new Set(runs.map((run) => run.serviceDate))].map((day) => (
          <section key={day} className="space-y-3">
            <h2 className="text-lg font-semibold">{weekdayAndDate(day)}</h2>
            {runs
              .filter((run) => run.serviceDate === day)
              .map((run) => (
                <OneRun key={run.id} run={run} all={runs} />
              ))}
          </section>
        ))
      }}
    </Loaded>
  )
}

function OneRun({ run, all }: { run: PlannedRun; all: PlannedRun[] }) {
  const { moment } = useFormats()
  const { status } = run
  const confirm = useAction(() => confirmRun(run.id), [runsKey])
  return (
    <div role="group" aria-label={words.run(run.code)} className={`${card} space-y-3 text-sm`}>
      <div className="flex flex-wrap justify-between gap-x-4">
        <div>
          <h3 className="text-base font-semibold">{words.run(run.code)}</h3>
          <p>{`${run.kitchen}, ${WINDOW[run.window]}`}</p>
          <p className="text-muted">{words.pickup(moment(run.pickupAt), run.minutes)}</p>
        </div>
        <div className="sm:text-right">
          <p className="font-medium">{RUN_STATUS[status]}</p>
          {run.courier ? <p>{[run.courier, run.driver].filter(Boolean).join(', ')}</p> : null}
          {run.assignNote ? <p className="text-muted">{run.assignNote}</p> : null}
          {run.note ? <p className="text-muted">{run.note}</p> : null}
        </div>
      </div>
      {run.tooLong ? <Notice tone="danger">{words.tooLong}</Notice> : null}
      <Stops run={run} all={all} />
      {run.offers.length > 0 ? (
        <ul aria-label={words.offers} className="border-t border-border pt-2">
          {run.offers.map((offer) => (
            <li key={`${offer.courier} ${offer.sentAt}`}>
              {`${offer.courier}: ${OFFER_STATUS[offer.status]}`}
              <span className="text-muted">
                {offer.status === 'OPEN' ? `, ${words.answerBy(moment(offer.respondBy))}` : null}
                {offer.answer ? `, “${offer.answer}”` : null}
              </span>
            </li>
          ))}
        </ul>
      ) : null}
      {status === 'SUGGESTED' ? (
        <Button disabled={confirm.isPending || run.tooLong} onClick={() => confirm.mutate()}>
          {words.confirm}
        </Button>
      ) : null}
      <Failure of={confirm} />
      {status === 'SEARCHING' ? <Search runId={run.id} /> : null}
      {status === 'ACCEPTED' ? <TakeBack runId={run.id} /> : null}
    </div>
  )
}

function Stops({ run, all }: { run: PlannedRun; all: PlannedRun[] }) {
  const { time } = useFormats()
  const move = useAction(
    ({ code, target }: { code: string; target: string }) => moveBox(code, target === NEW_RUN ? null : target),
    [runsKey],
  )
  const targets = all.filter(
    (other) =>
      other.id !== run.id &&
      other.status === 'SUGGESTED' &&
      other.kitchen === run.kitchen &&
      other.serviceDate === run.serviceDate &&
      other.window === run.window,
  )
  const options = [
    ['', words.stay],
    ...targets.map((other) => [other.id, words.toRun(other.code)] as const),
    ...(run.stops.length > 1 ? [[NEW_RUN, words.toNew] as const] : []),
  ] as const
  return (
    <>
      <ol className="divide-y divide-border">
        {run.stops.map((stop) => (
          <li key={stop.id} className="flex flex-wrap items-center justify-between gap-x-4 py-2">
            <span>
              <span className="font-mono font-medium">{stop.boxCode}</span> {stop.postcode}
            </span>
            {run.status === 'SUGGESTED' && options.length > 1 ? (
              <select
                aria-label={words.move(stop.boxCode)}
                className="h-10 rounded-md border border-border bg-surface px-2"
                value=""
                disabled={move.isPending}
                onChange={(event) => move.mutate({ code: stop.boxCode, target: event.target.value })}
              >
                {options.map(([value, label]) => (
                  <option key={value} value={value}>
                    {label}
                  </option>
                ))}
              </select>
            ) : (
              <span>
                {STOP_STATUS[stop.status]}
                {stop.finishedAt ? ` ${time(stop.finishedAt)}` : null}
                {stop.note ? <span className="text-muted">{`, ${stop.note}`}</span> : null}{' '}
                {stop.proof === 'PHOTO' || stop.failure === 'DAMAGED' ? (
                  <a className="text-primary underline" href={photoUrl(stop.id)} target="_blank" rel="noreferrer">
                    {words.photo}
                  </a>
                ) : null}
              </span>
            )}
          </li>
        ))}
      </ol>
      <Failure of={move} />
    </>
  )
}

/** The system asks one company after another by itself; staff can speed this up. */
function Search({ runId }: { runId: string }) {
  const [isOpen, setIsOpen] = useState(false)
  return isOpen ? (
    <Couriers runId={runId} onClose={() => setIsOpen(false)} />
  ) : (
    <Button variant="outline" onClick={() => setIsOpen(true)}>
      {words.choose}
    </Button>
  )
}

function Couriers({ runId, onClose }: { runId: string; onClose: () => void }) {
  const [chosen, setChosen] = useState<string[]>([])
  const [note, setNote] = useState('')
  const couriers = useQuery({
    queryKey: [...runsKey, 'couriers', runId],
    queryFn: ({ signal }) => fetchCouriers(runId, signal),
  })
  const offer = useAction(() => offerRun(runId, chosen), [runsKey], onClose)
  const [only] = chosen
  const assign = useAction(
    (courierId: string) => assignCourier(runId, { courierId, driverId: null, note: note.trim() }),
    [runsKey],
    onClose,
  )
  const isBusy = offer.isPending || assign.isPending
  return (
    <div className="space-y-3 rounded-md border border-border p-3">
      <fieldset>
        <legend className="font-medium">{words.companies}</legend>
        <Loaded query={couriers}>
          {(items) =>
            items.length === 0 ? (
              <p>{words.noCompany}</p>
            ) : (
              items.map(({ organisationId, name, worksThen, obstacles }) => (
                <Checkbox
                  key={organisationId}
                  disabled={obstacles.length > 0}
                  checked={chosen.includes(organisationId)}
                  onChange={(event) =>
                    setChosen((current) =>
                      event.target.checked
                        ? [...current, organisationId]
                        : current.filter((item) => item !== organisationId),
                    )
                  }
                  label={
                    <>
                      {name}{' '}
                      <span className="text-muted">
                        {`(${obstacles.join('; ') || (worksThen ? words.worksThen : words.otherTimes)})`}
                      </span>
                    </>
                  }
                />
              ))
            )
          }
        </Loaded>
      </fieldset>
      <Button disabled={isBusy || chosen.length === 0} onClick={() => offer.mutate()}>
        {words.ask}
      </Button>
      <Failure of={offer} />
      <Field
        id={`${runId}-note`}
        label={words.agreed}
        hint={words.agreedHint}
        maxLength={500}
        value={note}
        onChange={(event) => setNote(event.target.value)}
      />
      <div className="flex flex-wrap gap-2">
        <Button
          variant="outline"
          disabled={isBusy || chosen.length !== 1 || note.trim() === ''}
          onClick={() => (only ? assign.mutate(only) : undefined)}
        >
          {words.assign}
        </Button>
        <Button variant="outline" onClick={onClose}>
          {commonText.cancel}
        </Button>
      </div>
      <Failure of={assign} />
    </div>
  )
}

function TakeBack({ runId }: { runId: string }) {
  const [reason, setReason] = useState('')
  const takeBack = useAction(() => takeRunBack(runId, reason.trim()), [runsKey])
  return (
    <div className="flex flex-wrap items-end gap-2 border-t border-border pt-3">
      <div className="min-w-48 flex-1">
        <Field
          id={`${runId}-reason`}
          label={words.takeBackReason}
          maxLength={500}
          value={reason}
          onChange={(event) => setReason(event.target.value)}
        />
      </div>
      <Button variant="outline" disabled={takeBack.isPending || reason.trim() === ''} onClick={() => takeBack.mutate()}>
        {words.takeBack}
      </Button>
      <Failure of={takeBack} />
    </div>
  )
}
