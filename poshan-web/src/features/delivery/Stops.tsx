import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { card, TextLink } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { useAction } from '@/components/work/useAction'
import { STOP_STATUS } from '@/components/work/words'
import { deliveryKey, orderStops, type Run, type Stop } from './api'
import { FAILURE, text } from './text'
import { useWaitingProofs } from './useProofs'

const words = text.run
const ENDED = new Set<Stop['status']>(['DELIVERED', 'FAILED', 'CANCELLED'])

/** The doors in the order of the drive. The driver knows the streets and may change it. */
export function Stops({ organisationId, run }: { organisationId: string; run: Run }) {
  const { time } = useFormats()
  const saved = new Set(
    useWaitingProofs()
      .filter((proof) => proof.refused === undefined)
      .map((proof) => proof.stopId),
  )
  const open = run.stops.filter((stop) => !ENDED.has(stop.status))
  const order = useAction((stopIds: string[]) => orderStops(organisationId, run.id, stopIds), [
    deliveryKey(organisationId),
  ])
  const mayOrder = run.mine && (run.status === 'COLLECTED' || run.status === 'EN_ROUTE')

  function moveUp(position: number) {
    const stopIds = open.map((stop) => stop.id)
    const [moved] = stopIds.splice(position, 1)
    if (moved) {
      stopIds.splice(position - 1, 0, moved)
      order.mutate(stopIds)
    }
  }

  return (
    <section className={card}>
      <h2 className="text-lg font-semibold">{words.stops}</h2>
      <Failure of={order} />
      <ol className="mt-2 divide-y divide-border">
        {run.stops.map((stop) => {
          const position = open.indexOf(stop)
          return (
            <li key={stop.id} className="flex items-start justify-between gap-3 py-3">
              <div>
                <Place organisationId={organisationId} run={run} stop={stop} />
                <span className="block text-sm text-muted">
                  <span className="font-mono">{stop.boxCode}</span>
                  {stop.expectedAt && position >= 0 ? `, ${words.expected(time(stop.expectedAt))}` : null}
                </span>
                <span className="block text-sm font-medium">
                  {saved.has(stop.id)
                    ? words.saved
                    : stop.failure
                      ? `${STOP_STATUS[stop.status]}: ${FAILURE[stop.failure]}`
                      : STOP_STATUS[stop.status]}
                </span>
              </div>
              {mayOrder && position > 0 ? (
                <Button
                  variant="outline"
                  aria-label={words.up(stop.stopNo)}
                  disabled={order.isPending}
                  onClick={() => moveUp(position)}
                >
                  ↑
                </Button>
              ) : null}
            </li>
          )
        })}
      </ol>
    </section>
  )
}

/** Only the driver gets the address, and only for as long as it is needed. */
function Place({ organisationId, run, stop }: { organisationId: string; run: Run; stop: Stop }) {
  if (!stop.address) {
    return <span className="font-medium">{stop.postcode}</span>
  }
  return (
    <>
      <TextLink to={`/work/${organisationId}/runs/${run.id}/stops/${stop.id}`} className="font-medium">
        {`${stop.address.street} ${stop.address.houseNumber}`}
      </TextLink>{' '}
      {`${stop.address.postcode} ${stop.address.city}`}
    </>
  )
}
