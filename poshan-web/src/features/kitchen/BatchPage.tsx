import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useParams } from 'react-router'
import { useAllergens } from '@/components/market/food'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Facts, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { KitchenShell } from '@/components/work/KitchenShell'
import { useAction } from '@/components/work/useAction'
import { BATCH_STATUS } from '@/components/work/words'
import { weekdayAndDate } from '@/components/words/format'
import { CATEGORY, listed } from '@/components/words/words'
import { type Batch, changeSeen, kitchenKey, recordLot, recordTemperatures, schedule, startCooking } from './api'
import { ProblemReport } from './ProblemReport'
import { text } from './text'
import { weight } from './weight'

const words = text.batch
type WorkProps = { kitchenId: string; batch: Batch }

/** One meal to cook: what to do, which lots went in, how hot it was. */
export function BatchPage() {
  const { day = '', batchId } = useParams()
  return (
    <KitchenShell>
      {({ organisation, kitchen }) => (
        <>
          <TextLink to={`/work/${organisation.id}/cooking?day=${day}`} className="text-sm">
            {words.back}
          </TextLink>
          <Day kitchenId={kitchen.id} day={day} batchId={batchId} mayCook={organisation.hygieneConfirmed} />
        </>
      )}
    </KitchenShell>
  )
}

type DayProps = { kitchenId: string; day: string; batchId: string | undefined; mayCook: boolean }

function Day({ kitchenId, day, batchId, mayCook }: DayProps) {
  const work = useQuery(schedule(kitchenId, day, day))
  return (
    <Loaded query={work}>
      {(batches) => {
        const batch = batches.find((item) => item.id === batchId)
        return batch ? <Work key={batch.id} kitchenId={kitchenId} batch={batch} mayCook={mayCook} /> : <Notice>{words.gone}</Notice>
      }}
    </Loaded>
  )
}

function Work({ kitchenId, batch, mayCook }: WorkProps & { mayCook: boolean }) {
  const allergenNames = useAllergens()
  const { moment } = useFormats()
  const changes = [kitchenKey(kitchenId)]
  const start = useAction(() => startCooking(kitchenId, batch.id), changes)
  const seen = useAction(() => changeSeen(kitchenId, batch.id), changes)
  const { status, held } = batch
  const isCooking = status === 'IN_PREPARATION' || status === 'PREPARED'
  return (
    <>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h1 className="text-2xl font-semibold">{batch.name}</h1>
          <p className="text-muted">
            {[CATEGORY[batch.category], text.portions(batch.portions), text.eaten(weekdayAndDate(batch.serviceDate))].join(' · ')}
          </p>
          <p className="font-medium">{BATCH_STATUS[status]}</p>
        </div>
        {status === 'ACCEPTED' && mayCook && !held ? (
          <Button size="lg" disabled={start.isPending} onClick={() => start.mutate()}>
            {words.start}
          </Button>
        ) : null}
      </div>
      <Failure of={start} />
      {held ? <Notice tone="danger">{words.held}</Notice> : null}
      {batch.changeNote ? (
        <Notice tone="danger">
          <p>{batch.changeNote}</p>
          <Button variant="outline" disabled={seen.isPending} onClick={() => seen.mutate()}>
            {words.seen}
          </Button>
        </Notice>
      ) : null}
      <Failure of={seen} />
      <section className={`${card} space-y-3`}>
        <Facts
          rows={[
            [text.proposals.allergens, <strong key="a">{listed(allergenNames, batch.allergens) || text.proposals.noAllergens}</strong>],
            [words.portion, `${batch.portionG} g`],
            [words.packaging, batch.packaging],
            [words.readyBy, moment(batch.readyBy)],
          ]}
        />
        <h2 className="text-lg font-semibold">{words.steps}</h2>
        <ol className="list-decimal space-y-2 pl-5">
          {batch.steps.map((step, index) => (
            <li key={index}>{step}</li>
          ))}
        </ol>
      </section>
      <Ingredients kitchenId={kitchenId} batch={batch} mayRecord={isCooking && mayCook} />
      <Temperatures kitchenId={kitchenId} batch={batch} mayRecord={isCooking && mayCook && !held} />
      {(status === 'ACCEPTED' || status === 'IN_PREPARATION') && !held ? (
        <ProblemReport kitchenId={kitchenId} batch={batch} />
      ) : null}
    </>
  )
}

function Ingredients({ kitchenId, batch, mayRecord }: WorkProps & { mayRecord: boolean }) {
  const lotsOf = (ingredientId: string) => batch.lots.filter((lot) => lot.ingredientId === ingredientId)
  const done = batch.needs.filter((need) => lotsOf(need.ingredientId).length > 0).length
  return (
    <section className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.ingredients}</h2>
      <p className="text-sm text-muted">{words.lotsDone(done, batch.needs.length)}</p>
      <ul className="divide-y divide-border">
        {batch.needs.map((need) => {
          const lots = lotsOf(need.ingredientId)
          return (
            <li key={need.ingredientId} className="flex flex-wrap justify-between gap-x-4 py-2">
              <span>
                <span className="font-medium">{weight(need.grams)}</span> {need.name}
              </span>
              <span className={lots.length > 0 ? 'text-sm' : 'text-sm text-muted'}>
                {lots.map((lot) => words.lot(lot.lotNo, lot.supplier)).join(', ') || words.noLot}
              </span>
            </li>
          )
        })}
      </ul>
      {mayRecord ? <LotForm key={done} kitchenId={kitchenId} batch={batch} /> : null}
    </section>
  )
}

/** Starts with the first ingredient that has no lot yet. */
function LotForm({ kitchenId, batch }: WorkProps) {
  const next = batch.needs.find((need) => !batch.lots.some((lot) => lot.ingredientId === need.ingredientId))
  const [ingredientId, setIngredientId] = useState(next?.ingredientId ?? batch.needs[0]?.ingredientId ?? '')
  const [supplier, setSupplier] = useState('')
  const [lotNo, setLotNo] = useState('')
  const record = useAction(
    () => recordLot(kitchenId, batch.id, { ingredientId, supplier: supplier.trim(), lotNo: lotNo.trim() }),
    [kitchenKey(kitchenId)],
    () => setLotNo(''),
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    record.mutate()
  }

  return (
    <form onSubmit={submit} className="space-y-3 border-t border-border pt-3">
      <div className="grid gap-3 sm:grid-cols-3">
        <SelectField
          label={words.ingredient}
          value={ingredientId}
          onChange={(event) => setIngredientId(event.target.value)}
          options={batch.needs.map((need) => [need.ingredientId, need.name])}
        />
        <Field label={words.supplier} required maxLength={120} value={supplier} onChange={(event) => setSupplier(event.target.value)} />
        <Field label={words.lotNo} required maxLength={60} value={lotNo} onChange={(event) => setLotNo(event.target.value)} />
      </div>
      <Failure of={record} />
      <Button type="submit" size="lg" disabled={record.isPending}>
        {words.recordLot}
      </Button>
    </form>
  )
}

function Temperatures({ kitchenId, batch, mayRecord }: WorkProps & { mayRecord: boolean }) {
  const [core, setCore] = useState('')
  const [chilled, setChilled] = useState('')
  const record = useAction(
    () => recordTemperatures(kitchenId, batch.id, { coreCelsius: Number(core), chilledCelsius: Number(chilled) }),
    [kitchenKey(kitchenId)],
    () => {
      setCore('')
      setChilled('')
    },
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    record.mutate()
  }

  const celsius = (value: number) => `${value} °C`
  return (
    <section className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.temperatures}</h2>
      {batch.minCoreCelsius != null && batch.maxStorageCelsius != null ? (
        <p>{words.limits(celsius(batch.minCoreCelsius), celsius(batch.maxStorageCelsius))}</p>
      ) : null}
      {batch.coreCelsius != null && batch.chilledCelsius != null ? (
        <p className="text-sm text-muted">{words.measured(batch.coreCelsius, batch.chilledCelsius)}</p>
      ) : null}
      {batch.temperatureProblem ? <Notice tone="danger">{batch.temperatureProblem}</Notice> : null}
      {mayRecord ? (
        <form onSubmit={submit} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-2">
            <Field
              label={words.core}
              type="number"
              inputMode="decimal"
              step="0.1"
              min={-50}
              required
              value={core}
              onChange={(event) => setCore(event.target.value)}
            />
            <Field
              label={words.chilled}
              type="number"
              inputMode="decimal"
              step="0.1"
              min={-50}
              required
              value={chilled}
              onChange={(event) => setChilled(event.target.value)}
            />
          </div>
          <Failure of={record} />
          <Button type="submit" size="lg" disabled={record.isPending}>
            {words.measure}
          </Button>
        </form>
      ) : batch.status === 'ACCEPTED' ? (
        <p className="text-sm text-muted">{words.notCooking}</p>
      ) : null}
    </section>
  )
}
