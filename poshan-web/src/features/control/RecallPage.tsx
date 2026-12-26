import { useMutation, useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Checkbox, Notice, textButton } from '@/components/ui/parts'
import { ConfirmButton } from '@/components/work/ConfirmButton'
import { Failure } from '@/components/work/Failure'
import { StaffShell } from '@/components/work/StaffShell'
import { STAFF_MEAL_STATUS } from '@/components/work/words'
import { weekdayAndDate } from '@/components/words/format'
import { type IngredientOption, searchIngredients } from '@/services/api/profile'
import { type LotTrace, recallLot, traceBox, type TracedMeal, traceLot } from './api'
import { text } from './text'

const words = text.recall

type Lot = { ingredient: IngredientOption; lotNo: string }
type Result = { kind: 'lot'; lot: Lot; trace: LotTrace } | { kind: 'box'; code: string; meals: TracedMeal[] }

/** From a lot to every customer, or from a box back to the suppliers, and stopping what is not safe. */
export function RecallPage() {
  return (
    <StaffShell needs="RECALL">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <p className="max-w-2xl text-sm text-muted">{words.intro}</p>
      <Search />
    </StaffShell>
  )
}

/** Searches only when somebody asks for it, because the server writes down every look at customers. */
function Search() {
  const [result, setResult] = useState<Result | null>(null)
  const follow = useMutation({
    mutationFn: async (lot: Lot): Promise<Result> => ({
      kind: 'lot',
      lot,
      trace: await traceLot(lot.ingredient.id, lot.lotNo),
    }),
    onMutate: () => setResult(null),
    onSuccess: setResult,
  })
  const open = useMutation({
    mutationFn: async (code: string): Promise<Result> => ({ kind: 'box', code, meals: await traceBox(code) }),
    onMutate: () => setResult(null),
    onSuccess: setResult,
  })
  const isBusy = follow.isPending || open.isPending
  return (
    <>
      <div className="grid gap-4 lg:grid-cols-2">
        <LotForm isBusy={isBusy} onSearch={(lot) => follow.mutate(lot)} />
        <BoxForm isBusy={isBusy} onSearch={(code) => open.mutate(code)} />
      </div>
      <Failure of={{ error: follow.error ?? open.error }} />
      {result?.kind === 'lot' ? (
        <LotResult
          key={`${result.lot.ingredient.id}/${result.lot.lotNo}`}
          lot={result.lot}
          trace={result.trace}
          onRecalled={(trace) => setResult({ ...result, trace })}
        />
      ) : null}
      {result?.kind === 'box' ? (
        <section className={`${card} space-y-3`}>
          <h2 className="text-lg font-semibold">{words.resultBox(result.code)}</h2>
          <Meals meals={result.meals} onFollow={(lot) => follow.mutate(lot)} />
        </section>
      ) : null}
    </>
  )
}

function LotForm({ isBusy, onSearch }: { isBusy: boolean; onSearch: (lot: Lot) => void }) {
  const [search, setSearch] = useState('')
  const [ingredient, setIngredient] = useState<IngredientOption | null>(null)
  const [lotNo, setLotNo] = useState('')
  const wanted = search.trim()
  const matches = useQuery({
    queryKey: ['ingredient-search', wanted],
    queryFn: ({ signal }) => searchIngredients(wanted, signal),
    enabled: wanted.length >= 2 && !ingredient,
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    if (ingredient) {
      onSearch({ ingredient, lotNo: lotNo.trim() })
    }
  }

  return (
    <form onSubmit={submit} aria-label={words.lot} className={`${card} space-y-3 text-sm`}>
      <h2 className="text-lg font-semibold">{words.lot}</h2>
      {ingredient ? (
        <p className="flex items-center gap-3">
          <strong>{ingredient.name}</strong>
          <Button variant="outline" onClick={() => setIngredient(null)}>
            {words.change}
          </Button>
        </p>
      ) : (
        <div>
          <Field
            label={words.ingredient}
            hint={words.ingredientHint}
            value={search}
            onChange={(event) => setSearch(event.target.value)}
          />
          {matches.data?.length === 0 ? <p className="mt-2">{words.noMatch}</p> : null}
          {matches.data?.slice(0, 8).map((option) => (
            <Checkbox
              key={option.id}
              type="radio"
              name="ingredient"
              label={option.name}
              checked={false}
              onChange={() => setIngredient(option)}
            />
          ))}
          <Failure of={matches} />
        </div>
      )}
      <Field
        label={words.lotNo}
        required
        maxLength={80}
        value={lotNo}
        onChange={(event) => setLotNo(event.target.value)}
      />
      <Button type="submit" disabled={isBusy || !ingredient || lotNo.trim() === ''}>
        {words.search}
      </Button>
    </form>
  )
}

function BoxForm({ isBusy, onSearch }: { isBusy: boolean; onSearch: (code: string) => void }) {
  const [code, setCode] = useState('')

  function submit(event: FormEvent) {
    event.preventDefault()
    onSearch(code.trim())
  }

  return (
    <form onSubmit={submit} aria-label={words.box} className={`${card} space-y-3 text-sm`}>
      <h2 className="text-lg font-semibold">{words.box}</h2>
      <Field label={words.boxCode} required value={code} onChange={(event) => setCode(event.target.value)} />
      <Button type="submit" disabled={isBusy || code.trim() === ''}>
        {words.searchBox}
      </Button>
    </form>
  )
}

type LotResultProps = { lot: Lot; trace: LotTrace; onRecalled: (trace: LotTrace) => void }

function LotResult({ lot, trace, onRecalled }: LotResultProps) {
  return (
    <section className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.result(lot.ingredient.name, lot.lotNo)}</h2>
      {trace.recalled ? <Notice tone="danger">{words.recalled}</Notice> : null}
      <p className="text-sm font-medium">{trace.meals.length === 0 ? words.nothing : words.found(trace.meals.length)}</p>
      {trace.gaps.length > 0 ? (
        <div className="text-sm">
          <p className="font-medium text-danger">{words.gaps}</p>
          <ul className="list-disc pl-5">
            {trace.gaps.map((gap) => (
              <li key={gap}>{gap}</li>
            ))}
          </ul>
        </div>
      ) : null}
      <Meals meals={trace.meals} />
      {trace.recalled ? null : <Recall lot={lot} onRecalled={onRecalled} />}
    </section>
  )
}

function Recall({ lot, onRecalled }: { lot: Lot; onRecalled: (trace: LotTrace) => void }) {
  const [reason, setReason] = useState('')
  const recall = useMutation({
    mutationFn: () => recallLot({ ingredientId: lot.ingredient.id, lotNo: lot.lotNo, reason: reason.trim() }),
    networkMode: 'always',
    onSuccess: onRecalled,
  })
  return (
    <div className="space-y-3 border-t border-border pt-4 text-sm">
      <h3 className="text-base font-semibold">{words.call}</h3>
      <p className="max-w-2xl">{words.callHint}</p>
      <Field
        label={words.reason}
        required
        maxLength={500}
        value={reason}
        onChange={(event) => setReason(event.target.value)}
      />
      <ConfirmButton
        label={words.recall}
        confirm={words.recallConfirm}
        disabled={recall.isPending || reason.trim() === ''}
        onConfirm={() => recall.mutate()}
      />
      <Failure of={recall} />
    </div>
  )
}

const Meals = ({ meals, onFollow }: { meals: TracedMeal[]; onFollow?: (lot: Lot) => void }) => (
  <ul className="divide-y divide-border text-sm">
    {meals.map((meal, index) => (
      <li key={index} className="flex flex-wrap justify-between gap-x-6 gap-y-1 py-3">
        <div>
          <p className="font-medium">{meal.name}</p>
          <p className="text-muted">{`${weekdayAndDate(meal.serviceDate)}, ${meal.kitchen}, ${words.resultBox(meal.boxCode)}`}</p>
          <p>{STAFF_MEAL_STATUS[meal.status]}</p>
          {onFollow ? (
            <ul className="mt-2 space-y-1">
              {meal.lots.map((lot) => (
                <li key={`${lot.ingredientId}/${lot.lotNo}`}>
                  <button
                    type="button"
                    className={textButton}
                    onClick={() =>
                      onFollow({ ingredient: { id: lot.ingredientId, name: lot.ingredient }, lotNo: lot.lotNo })
                    }
                  >
                    {words.follow(lot.ingredient, lot.lotNo)}
                  </button>{' '}
                  <span className="text-muted">{words.supplier(lot.supplier)}</span>
                </li>
              ))}
            </ul>
          ) : null}
          {meal.lotsNotRecorded.length > 0 ? (
            <p className="text-danger">{words.notRecorded(meal.lotsNotRecorded.join(', '))}</p>
          ) : null}
        </div>
        <div className="sm:text-right">
          <p>{meal.customer}</p>
          <p className="text-muted">{meal.email}</p>
          {meal.phone ? <p className="text-muted">{meal.phone}</p> : null}
        </div>
      </li>
    ))}
  </ul>
)
