import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useMarkets } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Loaded } from '@/components/ui/parts'
import { ConfirmButton } from '@/components/work/ConfirmButton'
import { Failure } from '@/components/work/Failure'
import { MarketField } from '@/components/work/MarketField'
import { StaffShell } from '@/components/work/StaffShell'
import { useAction } from '@/components/work/useAction'
import type { Market } from '@/services/api/markets'
import { type Area, areasKey, createArea, fetchAreas, fetchDemand, fetchReadiness, savePostcodes, switchArea } from './api'
import { text } from './text'

const words = text.areas

/** Each postcode once, however they were separated. */
const postcodesIn = (value: string) => [...new Set(value.split(/[\s,;]+/).filter(Boolean))]

export function AreasPage() {
  return (
    <StaffShell needs="CONFIGURATION">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <Areas />
      <Demand />
    </StaffShell>
  )
}

function Areas() {
  const areas = useQuery({ queryKey: areasKey, queryFn: ({ signal }) => fetchAreas(signal) })
  const markets = useMarkets()
  return (
    <>
      <Loaded query={areas}>
        {(items) =>
          items.map((item) => (
            <AreaCard key={item.id} area={item} market={markets.find(({ code }) => code === item.market)} />
          ))
        }
      </Loaded>
      <NewArea markets={markets} />
    </>
  )
}

function AreaCard({ area, market }: { area: Area; market: Market | undefined }) {
  const { id, name, status } = area
  const [postcodes, setPostcodes] = useState(area.postcodes.join(' '))
  const isOpen = status === 'OPEN'
  const readiness = useQuery({
    queryKey: [...areasKey, id, 'readiness'],
    queryFn: ({ signal }) => fetchReadiness(id, signal),
    enabled: !isOpen,
  })
  const save = useAction(() => savePostcodes(id, postcodesIn(postcodes)), [areasKey])
  const change = useAction((action: 'open' | 'close') => switchArea(id, action), [areasKey])
  return (
    <div role="group" aria-label={name} className={`${card} space-y-4`}>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="text-lg font-semibold">{name}</h2>
          <p className="text-sm text-muted">{[market?.name ?? area.market, words.status[status]].join(' · ')}</p>
        </div>
        {isOpen ? (
          <ConfirmButton
            label={words.close}
            confirm={words.confirmClose(name)}
            disabled={change.isPending}
            onConfirm={() => change.mutate('close')}
          />
        ) : (
          <Button disabled={!readiness.data?.ready || change.isPending} onClick={() => change.mutate('open')}>
            {words.open}
          </Button>
        )}
      </div>
      <Failure of={change} />
      {isOpen ? null : (
        <Loaded query={readiness}>
          {({ ready, missing }) =>
            ready ? (
              <p className="text-sm">{words.ready}</p>
            ) : (
              <div className="text-sm">
                <h3 className="font-medium">{words.missing}</h3>
                <ul className="list-disc pl-5">
                  {missing.map((item) => (
                    <li key={item}>{item}</li>
                  ))}
                </ul>
              </div>
            )
          }
        </Loaded>
      )}
      <Field
        id={`${id}-postcodes`}
        label={words.postcodes}
        hint={market ? words.postcodesLike(market.postcodeExample) : words.postcodesHint}
        value={postcodes}
        onChange={(event) => setPostcodes(event.target.value)}
      />
      <Failure of={save} />
      <Button variant="outline" disabled={save.isPending} onClick={() => save.mutate()}>
        {words.savePostcodes}
      </Button>
    </div>
  )
}

function NewArea({ markets: known }: { markets: Market[] }) {
  const [market, setMarket] = useState('')
  const [name, setName] = useState('')
  const [postcodes, setPostcodes] = useState('')
  const create = useAction(createArea, [areasKey], () => {
    setName('')
    setPostcodes('')
  })

  const example = known.find(({ code }) => code === market)?.postcodeExample

  function submit(event: FormEvent) {
    event.preventDefault()
    create.mutate({ name: name.trim(), market, postcodes: postcodesIn(postcodes) })
  }

  return (
    <form onSubmit={submit} aria-label={words.create} className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.create}</h2>
      <MarketField markets={known} value={market} onChange={setMarket} />
      <Field label={words.name} required maxLength={100} value={name} onChange={(event) => setName(event.target.value)} />
      <Field
        label={words.postcodes}
        hint={example ? words.postcodesLike(example) : words.postcodesHint}
        required
        value={postcodes}
        onChange={(event) => setPostcodes(event.target.value)}
      />
      <Failure of={create} />
      <Button type="submit" disabled={create.isPending}>
        {words.submit}
      </Button>
    </form>
  )
}

function Demand() {
  const markets = useMarkets()
  const demand = useQuery({ queryKey: [...areasKey, 'demand'], queryFn: ({ signal }) => fetchDemand(signal) })
  return (
    <section className={card}>
      <h2 className="text-lg font-semibold">{words.demand}</h2>
      <Loaded query={demand}>
        {(rows) =>
          rows.length === 0 ? (
            <p className="mt-2 text-sm text-muted">{words.noDemand}</p>
          ) : (
            <table className="mt-2 text-left text-sm">
              <thead>
                <tr>
                  <th className="pr-8 font-medium">{words.country}</th>
                  <th className="pr-8 font-medium">{words.postcode}</th>
                  <th className="font-medium">{words.requests}</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((row) => (
                  <tr key={`${row.market} ${row.postcode}`}>
                    <td className="pr-8">{markets.find(({ code }) => code === row.market)?.name ?? row.market}</td>
                    <td className="pr-8">{row.postcode}</td>
                    <td>{row.requests}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )
        }
      </Loaded>
    </section>
  )
}
