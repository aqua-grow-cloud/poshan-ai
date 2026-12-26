import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useParams } from 'react-router'
import { useAllergens } from '@/components/market/food'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Checkbox, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { KitchenShell } from '@/components/work/KitchenShell'
import { ScanField } from '@/components/work/ScanField'
import { useAction } from '@/components/work/useAction'
import { workText } from '@/components/work/words'
import { weekdayAndDate } from '@/components/words/format'
import { listed } from '@/components/words/words'
import { type Box, boxes, closeBox, confirmRemoval, kitchenKey, packPortion } from './api'
import { BOX_STATUS, text } from './text'

const words = text.box

/** Every portion is scanned into its box, so that nobody gets the food of somebody else. */
export function BoxPage() {
  const { day = '', code = '' } = useParams()
  return (
    <KitchenShell>
      {({ organisation, kitchen }) => (
        <>
          <div className="flex flex-wrap justify-between gap-3 text-sm">
            <TextLink to={`/work/${organisation.id}/packing?day=${day}`}>{words.back}</TextLink>
            <TextLink to={`/work/${organisation.id}/labels/${day}?box=${code}`}>{words.label}</TextLink>
          </div>
          <Find kitchenId={kitchen.id} day={day} code={code} mayPack={organisation.hygieneConfirmed} />
        </>
      )}
    </KitchenShell>
  )
}

function Find({ kitchenId, day, code, mayPack }: { kitchenId: string; day: string; code: string; mayPack: boolean }) {
  const list = useQuery(boxes(kitchenId, day))
  return (
    <Loaded query={list}>
      {(items) => {
        const box = items.find((item) => item.code === code)
        return box ? <Contents key={code} kitchenId={kitchenId} box={box} mayPack={mayPack} /> : <Notice>{words.gone}</Notice>
      }}
    </Loaded>
  )
}

function Contents({ kitchenId, box, mayPack }: { kitchenId: string; box: Box; mayPack: boolean }) {
  const allergenNames = useAllergens()
  const { code, meals, status } = box
  const changes = [kitchenKey(kitchenId)]
  const [lastIn, setLastIn] = useState('')
  const pack = useAction(
    (mealCode: string) => packPortion(kitchenId, code, mealCode).then(() => mealCode),
    changes,
    setLastIn,
  )
  const removal = useAction(() => confirmRemoval(kitchenId, code), changes)
  return (
    <>
      <div>
        <h1 className="text-2xl font-semibold">{words.title(code)}</h1>
        <p>{words.forWhom(box.firstName, weekdayAndDate(box.serviceDate))}</p>
        <p className="font-medium">{BOX_STATUS[status]}</p>
      </div>
      {box.needsCheck ? (
        <Notice tone="danger">
          <p>{words.removal}</p>
          {mayPack ? (
            <Button disabled={removal.isPending} onClick={() => removal.mutate()}>
              {words.removed}
            </Button>
          ) : null}
        </Notice>
      ) : null}
      <Failure of={removal} />
      {status === 'OPEN' && mayPack ? (
        <ScanField
          label={words.scanPortion}
          onScan={(mealCode) => {
            setLastIn('')
            pack.mutate(mealCode)
          }}
        />
      ) : null}
      <Failure of={pack} />
      {lastIn ? <Notice>{words.isIn(lastIn)}</Notice> : null}
      <section className={card}>
        <h2 className="text-lg font-semibold">{words.contents}</h2>
        <ul className="mt-2 divide-y divide-border">
          {meals.map((meal) => (
            <li key={meal.code} className="flex flex-wrap justify-between gap-x-4 py-3">
              <span>
                <span className="font-medium">{meal.name}</span>
                <span className="block text-sm text-muted">
                  <span className="font-mono">{meal.code}</span>
                  {meal.allergens.length > 0 ? ` · ${listed(allergenNames, meal.allergens)}` : null}
                </span>
              </span>
              {meal.held ? (
                <strong className="text-danger">{workText.stopped}</strong>
              ) : (
                <span className={meal.packed ? 'font-medium text-primary' : 'text-muted'}>
                  {meal.packed ? words.in : words.missing}
                </span>
              )}
            </li>
          ))}
        </ul>
      </section>
      {status === 'OPEN' && mayPack ? (
        <Checklist kitchenId={kitchenId} code={code} isComplete={meals.every((meal) => meal.packed && !meal.held)} />
      ) : null}
    </>
  )
}

function Checklist({ kitchenId, code, isComplete }: { kitchenId: string; code: string; isComplete: boolean }) {
  const [celsius, setCelsius] = useState('')
  const [labelled, setLabelled] = useState(false)
  const [sealed, setSealed] = useState(false)
  const close = useAction(
    () => closeBox(kitchenId, code, { celsius: Number(celsius), labelled, sealed }),
    [kitchenKey(kitchenId)],
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    close.mutate()
  }

  return (
    <form onSubmit={submit} className={`${card} space-y-2`}>
      <h2 className="text-lg font-semibold">{words.checklist}</h2>
      <div className="max-w-xs">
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
      <Checkbox label={words.labelled} checked={labelled} onChange={(event) => setLabelled(event.target.checked)} />
      <Checkbox label={words.sealed} checked={sealed} onChange={(event) => setSealed(event.target.checked)} />
      <Failure of={close} />
      <Button type="submit" size="lg" disabled={close.isPending || !isComplete || !labelled || !sealed || celsius === ''}>
        {words.close}
      </Button>
    </form>
  )
}
