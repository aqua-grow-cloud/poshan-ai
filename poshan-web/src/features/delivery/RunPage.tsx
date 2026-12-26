import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Facts, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { ConfirmButton } from '@/components/work/ConfirmButton'
import { Failure } from '@/components/work/Failure'
import { useAction } from '@/components/work/useAction'
import { RUN_STATUS } from '@/components/work/words'
import type { MyOrganisation } from '@/services/api/work'
import { breakDown, changeDriver, deliveryKey, giveBack, type Run, runs, startRun } from './api'
import { DeliveryShell } from './DeliveryShell'
import { DriverSelect } from './DriverSelect'
import { Pickup } from './Pickup'
import { Stops } from './Stops'
import { text } from './text'

const words = text.run
/** While the kitchen scans and confirms on its own screen. */
const LOOK_AGAIN_MS = 10_000

/** One run from the pickup to the last door. */
export function RunPage() {
  const { runId } = useParams()
  return (
    <DeliveryShell>
      {(organisation) => (
        <>
          <TextLink to={`/work/${organisation.id}/runs`} className="text-sm">
            {words.back}
          </TextLink>
          <Find organisation={organisation} runId={runId} />
        </>
      )}
    </DeliveryShell>
  )
}

function Find({ organisation, runId }: { organisation: MyOrganisation; runId: string | undefined }) {
  const list = useQuery({
    ...runs(organisation.id),
    refetchInterval: (query) =>
      query.state.data?.find((run) => run.id === runId)?.status === 'ACCEPTED' ? LOOK_AGAIN_MS : false,
  })
  return (
    <Loaded query={list}>
      {(items) => {
        const run = items.find((item) => item.id === runId)
        return run ? <OneRun organisation={organisation} run={run} /> : <Notice>{words.gone}</Notice>
      }}
    </Loaded>
  )
}

function OneRun({ organisation, run }: { organisation: MyOrganisation; run: Run }) {
  const { moment, time } = useFormats()
  const { status, mine } = run
  const isDriving = status === 'COLLECTED' || status === 'EN_ROUTE'
  const mayPlan = status === 'ACCEPTED' && organisation.mayAcceptWork
  return (
    <>
      <div>
        <h1 className="text-2xl font-semibold">{words.title(run.code)}</h1>
        <p className="font-medium">{RUN_STATUS[status]}</p>
        {!mine && run.driver ? <p>{words.drivenBy(run.driver)}</p> : null}
      </div>
      {run.takenOver && status === 'ACCEPTED' ? <Notice>{words.takenOver}</Notice> : null}
      <section className={card}>
        <Facts
          rows={[
            [words.kitchen, `${run.kitchen}, ${run.kitchenAddress}`],
            ...(run.kitchenPhone
              ? ([
                  [
                    words.phone,
                    <a key="phone" className="text-primary underline" href={`tel:${run.kitchenPhone.replaceAll(' ', '')}`}>
                      {run.kitchenPhone}
                    </a>,
                  ],
                ] as const)
              : []),
            [words.pickup, moment(run.pickupAt)],
            [words.window, `${time(run.windowFrom)} – ${time(run.windowTo)}`],
          ]}
        />
      </section>
      {mine && status === 'ACCEPTED' ? <Pickup organisation={organisation} run={run} /> : null}
      {mine && status === 'COLLECTED' ? <Start organisationId={organisation.id} runId={run.id} /> : null}
      <Stops organisationId={organisation.id} run={run} />
      {mayPlan ? <Plan organisationId={organisation.id} run={run} /> : null}
      {mine && isDriving ? <Breakdown organisationId={organisation.id} runId={run.id} /> : null}
    </>
  )
}

function Start({ organisationId, runId }: { organisationId: string; runId: string }) {
  const start = useAction(() => startRun(organisationId, runId), [deliveryKey(organisationId)])
  return (
    <>
      <Button size="lg" disabled={start.isPending} onClick={() => start.mutate()}>
        {words.start}
      </Button>
      <Failure of={start} />
    </>
  )
}

/** For whoever plans for the company, before the pickup. */
function Plan({ organisationId, run }: { organisationId: string; run: Run }) {
  const navigate = useNavigate()
  const [driverId, setDriverId] = useState('')
  const [reason, setReason] = useState('')
  const changes = [deliveryKey(organisationId)]
  const change = useAction(() => changeDriver(organisationId, run.id, driverId), changes)
  const withdraw = useAction(
    () => giveBack(organisationId, run.id, reason.trim()),
    changes,
    () => void navigate(`/work/${organisationId}/runs`),
  )
  return (
    <section className={`${card} space-y-4`}>
      <div className="flex flex-wrap items-end gap-2">
        <div className="min-w-48 flex-1">
          <DriverSelect id="driver" organisationId={organisationId} value={driverId} onChange={setDriverId} />
        </div>
        <Button variant="outline" disabled={change.isPending || driverId === ''} onClick={() => change.mutate()}>
          {words.changeDriver}
        </Button>
      </div>
      <Failure of={change} />
      <Field
        label={words.withdrawReason}
        maxLength={500}
        value={reason}
        onChange={(event) => setReason(event.target.value)}
      />
      <ConfirmButton
        label={words.withdraw}
        confirm={words.withdrawConfirm}
        disabled={withdraw.isPending || reason.trim() === ''}
        onConfirm={() => withdraw.mutate()}
      />
      <Failure of={withdraw} />
    </section>
  )
}

function Breakdown({ organisationId, runId }: { organisationId: string; runId: string }) {
  const [reason, setReason] = useState('')
  const report = useAction(() => breakDown(organisationId, runId, reason.trim()), [deliveryKey(organisationId)])
  return (
    <section className={`${card} space-y-4`}>
      <Field
        label={words.breakdownReason}
        maxLength={500}
        value={reason}
        onChange={(event) => setReason(event.target.value)}
      />
      <ConfirmButton
        label={words.breakdown}
        confirm={words.breakdownConfirm}
        disabled={report.isPending || reason.trim() === ''}
        onConfirm={() => report.mutate()}
      />
      <Failure of={report} />
    </section>
  )
}
