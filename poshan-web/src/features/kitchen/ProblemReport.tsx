import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Checkbox } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { useAction } from '@/components/work/useAction'
import { commonText } from '@/components/words/commonText'
import { keysOf } from '@/components/words/words'
import { searchIngredients } from '@/services/api/profile'
import { type Batch, kitchenKey, reportProblem } from './api'
import { PROBLEM, text } from './text'

const words = text.problem

/** The portions at risk wait for the platform; the others go on. */
export function ProblemReport({ kitchenId, batch }: { kitchenId: string; batch: Batch }) {
  const [isOpen, setIsOpen] = useState(false)
  if (!isOpen) {
    return (
      <Button variant="outline" size="lg" onClick={() => setIsOpen(true)}>
        {words.title}
      </Button>
    )
  }
  return <Report kitchenId={kitchenId} batch={batch} onClose={() => setIsOpen(false)} />
}

function Report({ kitchenId, batch, onClose }: { kitchenId: string; batch: Batch; onClose: () => void }) {
  const [reason, setReason] = useState<string>('INGREDIENT')
  const [portions, setPortions] = useState(String(batch.portions))
  const [note, setNote] = useState('')
  const [missing, setMissing] = useState('')
  const [substitute, setSubstitute] = useState('')
  const [photo, setPhoto] = useState<File | null>(null)
  const isIngredient = reason === 'INGREDIENT'
  const send = useAction(
    () =>
      reportProblem(kitchenId, batch.id, {
        reason,
        portions,
        note: note.trim(),
        replacement: isIngredient && missing && substitute ? { missing, substitute } : null,
        photo,
      }),
    [kitchenKey(kitchenId)],
    onClose,
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    send.mutate()
  }

  return (
    <form onSubmit={submit} aria-label={words.title} className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.title}</h2>
      <div className="grid gap-3 sm:grid-cols-2">
        <SelectField
          label={words.reason}
          value={reason}
          onChange={(event) => setReason(event.target.value)}
          options={keysOf(PROBLEM).map((key) => [key, PROBLEM[key]])}
        />
        <Field
          label={words.portions}
          type="number"
          min={1}
          max={batch.portions}
          required
          value={portions}
          onChange={(event) => setPortions(event.target.value)}
        />
      </div>
      <Field label={words.note} required maxLength={1000} value={note} onChange={(event) => setNote(event.target.value)} />
      {isIngredient ? (
        <>
          <SelectField
            label={words.missing}
            value={missing}
            onChange={(event) => setMissing(event.target.value)}
            options={[['', words.noMissing], ...batch.needs.map((need) => [need.ingredientId, need.name] as const)]}
          />
          {missing ? <Replacement chosen={substitute} onChoose={setSubstitute} /> : null}
        </>
      ) : null}
      <Field
        label={words.photo}
        type="file"
        accept="image/jpeg,image/png"
        className="py-1.5"
        onChange={(event) => setPhoto(event.target.files?.[0] ?? null)}
      />
      <Failure of={send} />
      <div className="flex gap-2">
        <Button type="submit" size="lg" disabled={send.isPending}>
          {words.send}
        </Button>
        <Button variant="outline" size="lg" onClick={onClose}>
          {commonText.cancel}
        </Button>
      </div>
    </form>
  )
}

function Replacement({ chosen, onChoose }: { chosen: string; onChoose: (ingredientId: string) => void }) {
  const [search, setSearch] = useState('')
  const wanted = search.trim()
  const matches = useQuery({
    queryKey: ['ingredient-search', wanted],
    queryFn: ({ signal }) => searchIngredients(wanted, signal),
    enabled: wanted.length >= 2,
  })
  return (
    <div>
      <Field
        label={words.search}
        hint={words.searchHint}
        value={search}
        onChange={(event) => {
          setSearch(event.target.value)
          onChoose('')
        }}
      />
      {matches.data?.length === 0 ? <p className="mt-2 text-sm">{words.noMatch}</p> : null}
      {matches.data?.slice(0, 8).map((ingredient) => (
        <Checkbox
          key={ingredient.id}
          type="radio"
          name="substitute"
          label={ingredient.name}
          checked={chosen === ingredient.id}
          onChange={() => onChoose(ingredient.id)}
        />
      ))}
    </div>
  )
}
