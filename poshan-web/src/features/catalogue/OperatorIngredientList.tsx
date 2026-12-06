import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { StatusBadge } from '@/components/recipes/StatusActions'
import { Button } from '@/components/ui/button'
import type { IngredientSummary, ReviewStatus } from '@/services/api/catalogue'
import { moveIngredients } from './api'

/** The one step each state may take, and what the button says: the same rules as one ingredient on its own page. */
const STEPS: Record<ReviewStatus, { to: ReviewStatus; verb: string }[]> = {
  DRAFT: [{ to: 'REVIEWED', verb: 'Mark reviewed' }],
  REVIEWED: [
    { to: 'PUBLISHED', verb: 'Publish' },
    { to: 'DRAFT', verb: 'Send back to draft' },
  ],
  PUBLISHED: [{ to: 'DRAFT', verb: 'Send back to draft' }],
}

const countOf = (n: number) => `${n} ${n === 1 ? 'ingredient' : 'ingredients'}`

/** The ingredient list with tick boxes, so a whole selection moves one step in one go (all or none). */
export function OperatorIngredientList({ ingredients }: { ingredients: IngredientSummary[] }) {
  const queryClient = useQueryClient()
  const [selected, setSelected] = useState<ReadonlySet<string>>(new Set())
  const [done, setDone] = useState<string | null>(null)
  const move = useMutation({
    mutationFn: ({ ids, to }: { ids: string[]; to: ReviewStatus; verb: string }) => moveIngredients(ids, to),
    onSuccess: (moved, { verb }) => {
      setSelected(new Set())
      setDone(`${verb}: ${countOf(moved.length)}.`)
      return queryClient.invalidateQueries({ queryKey: ['operator'] })
    },
  })

  // Only what is still on screen counts, so changing the filter cannot move something out of sight.
  const chosen = ingredients.filter((ingredient) => selected.has(ingredient.id))
  const states = [...new Set(chosen.map((ingredient) => ingredient.status))]
  const allChosen = chosen.length === ingredients.length

  const toggle = (id: string) => {
    setDone(null)
    move.reset()
    setSelected((current) => {
      const next = new Set(current)
      if (!next.delete(id)) next.add(id)
      return next
    })
  }
  const toggleAll = () => {
    setDone(null)
    move.reset()
    setSelected(allChosen ? new Set() : new Set(ingredients.map((ingredient) => ingredient.id)))
  }

  return (
    <div className="space-y-2">
      <div className="flex flex-wrap items-center justify-between gap-2 text-sm">
        <label className="flex items-center gap-2">
          <input type="checkbox" checked={allChosen} onChange={toggleAll} />
          Select all shown
        </label>
        {chosen.length > 0 ? (
          <div className="flex flex-wrap items-center gap-2">
            <span className="text-muted">{countOf(chosen.length)} selected</span>
            {states.length === 1
              ? STEPS[states[0]!].map((step) => (
                  <Button
                    key={step.to}
                    type="button"
                    variant={step.to === 'PUBLISHED' ? 'primary' : 'outline'}
                    disabled={move.isPending}
                    onClick={() => move.mutate({ ids: chosen.map((i) => i.id), to: step.to, verb: step.verb })}
                  >
                    {step.verb} ({chosen.length})
                  </Button>
                ))
              : <span className="text-muted">Pick ingredients in the same state to move them together.</span>}
          </div>
        ) : null}
      </div>
      {move.isError ? (
        <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
          {move.error.message}
        </p>
      ) : null}
      {done ? (
        <p role="status" className="rounded-md border border-primary/40 p-3 text-sm">
          {done}
        </p>
      ) : null}
      <ul className="divide-y divide-border rounded-xl border border-border bg-surface">
        {ingredients.map((ingredient) => (
          <li key={ingredient.id} className="flex items-center gap-3 pl-3">
            <input
              type="checkbox"
              aria-label={`Select ${ingredient.name}`}
              checked={selected.has(ingredient.id)}
              onChange={() => toggle(ingredient.id)}
            />
            <Link to={`/operator/ingredients/${ingredient.id}`} className="flex flex-1 items-center justify-between gap-2 p-3 text-sm hover:bg-background">
              <span className="font-medium">{ingredient.name}</span>
              <span className="flex items-center gap-3 text-xs text-muted">
                {ingredient.dietClass.toLowerCase()}
                <StatusBadge status={ingredient.status} />
              </span>
            </Link>
          </li>
        ))}
      </ul>
    </div>
  )
}
