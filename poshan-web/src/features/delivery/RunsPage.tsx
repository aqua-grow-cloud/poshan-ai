import { useQuery } from '@tanstack/react-query'
import { useFormats } from '@/components/market/useFormats'
import { card, Loaded, TextLink } from '@/components/ui/parts'
import { RUN_STATUS } from '@/components/work/words'
import { runs } from './api'
import { DeliveryShell } from './DeliveryShell'
import { text } from './text'

const words = text.runs

/** The runs of the last days and the next ones. A driver sees only their own. */
export function RunsPage() {
  return (
    <DeliveryShell>
      {(organisation) => (
        <>
          <h1 className="text-2xl font-semibold">{words.title}</h1>
          <Runs organisationId={organisation.id} />
        </>
      )}
    </DeliveryShell>
  )
}

function Runs({ organisationId }: { organisationId: string }) {
  const { moment } = useFormats()
  const list = useQuery(runs(organisationId))
  return (
    <Loaded query={list}>
      {(items) =>
        items.length === 0 ? (
          <p className="text-sm">{words.none}</p>
        ) : (
          <ul className={`${card} divide-y divide-border py-2 text-sm`}>
            {items.map((run) => (
              <li key={run.id} className="flex flex-wrap justify-between gap-x-4 py-3">
                <span>
                  <TextLink to={`/work/${organisationId}/runs/${run.id}`} className="text-base font-medium">
                    {text.run.title(run.code)}
                  </TextLink>
                  <span className="block">{moment(run.pickupAt)}</span>
                  <span className="block text-muted">{`${run.kitchen}, ${words.stops(run.stops.length)}`}</span>
                </span>
                <span className="sm:text-right">
                  <span className="font-medium">{RUN_STATUS[run.status]}</span>
                  {run.driver ? <span className="block text-muted">{words.driver(run.driver)}</span> : null}
                </span>
              </li>
            ))}
          </ul>
        )
      }
    </Loaded>
  )
}
