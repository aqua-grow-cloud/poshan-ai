import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Button } from '@/components/ui/button'
import { card, Loaded, Notice } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { OrganisationShell } from '@/components/work/OrganisationShell'
import { useAction } from '@/components/work/useAction'
import { keysOf, WEEKDAY, WINDOW } from '@/components/words/words'
import { fetchTimes, type Slot, saveTimes, timesKey } from './api'
import { text } from './text'

const words = text.times

/** When and where a delivery company works. */
export function TimesPage() {
  return (
    <OrganisationShell type="DELIVERY" ownerOnly>
      {({ id, market }) => <Times organisationId={id} market={market} />}
    </OrganisationShell>
  )
}

function Times({ organisationId, market }: { organisationId: string; market: string }) {
  const times = useQuery({
    queryKey: timesKey(organisationId),
    queryFn: ({ signal }) => fetchTimes(organisationId, market, signal),
  })
  return (
    <>
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <p className="max-w-2xl text-sm text-muted">{words.intro}</p>
      <Loaded query={times}>
        {({ areas, slots }) =>
          areas.length === 0 ? <p>{words.noAreas}</p> : <TimesForm organisationId={organisationId} areas={areas} saved={slots} />
        }
      </Loaded>
    </>
  )
}

type TimesFormProps = { organisationId: string; areas: { id: string; name: string }[]; saved: Slot[] }

function TimesForm({ organisationId, areas, saved }: TimesFormProps) {
  const [slots, setSlots] = useState(saved)
  const save = useAction((next: Slot[]) => saveTimes(organisationId, next), [timesKey(organisationId)])
  const isSame = (a: Slot, b: Slot) => a.areaId === b.areaId && a.window === b.window && a.weekday === b.weekday
  const toggle = (slot: Slot) =>
    setSlots(slots.some((item) => isSame(item, slot)) ? slots.filter((item) => !isSame(item, slot)) : [...slots, slot])
  return (
    <div className="space-y-4">
      {areas.map((area) => (
        <fieldset key={area.id} aria-label={area.name} className={card}>
          <h2 className="font-semibold">{area.name}</h2>
          <table className="mt-2 w-full table-fixed text-left text-sm">
            <thead>
              <tr>
                <td />
                {keysOf(WINDOW).map((window) => (
                  <th key={window} scope="col" className="p-1 font-normal text-muted">
                    {WINDOW[window]}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {keysOf(WEEKDAY).map((weekday) => (
                <tr key={weekday}>
                  <th scope="row" className="py-1 font-medium">
                    {WEEKDAY[weekday]}
                  </th>
                  {keysOf(WINDOW).map((window) => {
                    const slot = { areaId: area.id, window, weekday }
                    return (
                      <td key={window}>
                        <label className="flex h-10 items-center px-1">
                          <input
                            type="checkbox"
                            className="size-5"
                            aria-label={words.slot(WEEKDAY[weekday], WINDOW[window])}
                            checked={slots.some((item) => isSame(item, slot))}
                            onChange={() => toggle(slot)}
                          />
                        </label>
                      </td>
                    )
                  })}
                </tr>
              ))}
            </tbody>
          </table>
        </fieldset>
      ))}
      <Failure of={save} />
      {save.isSuccess ? <Notice>{text.saved}</Notice> : null}
      <Button size="lg" disabled={save.isPending} onClick={() => save.mutate(slots)}>
        {text.save}
      </Button>
    </div>
  )
}
