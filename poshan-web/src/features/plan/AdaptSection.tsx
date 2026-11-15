import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Button } from '@/components/ui/button'
import type { AdaptationPreview } from '@/services/api/adaptation'
import type { Nutrients } from '@/services/api/catalogue'
import { fetchAdaptable, fetchAiStatus, proposeAdaptation, saveAdaptation } from './api'

const ROWS: { label: string; key: keyof Nutrients; unit: string }[] = [
  { label: 'Energy', key: 'kcal', unit: 'kcal' },
  { label: 'Protein', key: 'proteinG', unit: 'g' },
  { label: 'Carbohydrate', key: 'carbsG', unit: 'g' },
  { label: 'Fat', key: 'fatG', unit: 'g' },
  { label: 'Fibre', key: 'fibreG', unit: 'g' },
]

function amount(value: number | null | undefined, unit: string): string {
  return value === null || value === undefined ? 'not available' : `${value.toLocaleString('en-GB', { maximumFractionDigits: 1 })} ${unit}`
}

/**
 * Recipes the person cannot use as they are (an ingredient they avoid, or one that breaks their diet), and a way to
 * ask the AI for a version that fits: it proposes what to swap or leave out, the person sees the changes and the
 * nutrition before and after, and saves or discards. Nothing is saved until they say so.
 */
export function AdaptSection() {
  const queryClient = useQueryClient()
  const adaptable = useQuery({ queryKey: ['adaptable'], queryFn: ({ signal }) => fetchAdaptable(signal) })
  const status = useQuery({ queryKey: ['ai-status'], queryFn: ({ signal }) => fetchAiStatus(signal) })
  const [preview, setPreview] = useState<AdaptationPreview | null>(null)
  const [saved, setSaved] = useState<string | null>(null)

  const propose = useMutation({
    mutationFn: proposeAdaptation,
    onSuccess: (result) => {
      setSaved(null)
      setPreview(result)
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: ['ai-status'] }),
  })
  const save = useMutation({
    mutationFn: (proposal: AdaptationPreview) => saveAdaptation(proposal.recipeId, proposal.changes),
    onSuccess: async (card) => {
      setPreview(null)
      setSaved(card.name)
      await Promise.all([
        queryClient.invalidateQueries({ queryKey: ['adaptable'] }),
        queryClient.invalidateQueries({ queryKey: ['plan-candidates'] }),
      ])
    },
  })

  if (adaptable.isPending || adaptable.isError || (adaptable.data.length === 0 && !saved && !preview)) {
    return null
  }
  const aiOn = status.data?.available ?? false
  const usesLeft = status.data?.remainingToday ?? 0

  return (
    <section aria-label="Recipes I could adapt" className="space-y-3 rounded-xl border border-border p-4">
      <h3 className="font-medium">Recipes I could adapt</h3>
      <p className="text-xs text-muted">
        These contain something you avoid or that does not fit your diet. The AI can suggest what to swap or leave out. It sees only
        this recipe's name and the ingredients to change, nothing about you, and nothing is saved until you say so.
      </p>
      {saved ? (
        <p role="status" className="rounded-md border border-primary/40 p-3 text-sm">
          Saved “{saved}”. You can pick it from the list above.
        </p>
      ) : null}
      {propose.isError ? (
        <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
          {propose.error.message}
        </p>
      ) : null}
      {save.isError ? (
        <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
          {save.error.message}
        </p>
      ) : null}

      {preview ? (
        <Proposal preview={preview} busy={save.isPending} onSave={() => save.mutate(preview)} onDiscard={() => setPreview(null)} />
      ) : (
        <ul className="divide-y divide-border rounded-xl border border-border">
          {adaptable.data.map(({ recipe, conflictingIngredients }) => (
            <li key={recipe.id} className="flex flex-wrap items-center justify-between gap-2 p-3 text-sm">
              <span>
                <span className="font-medium">{recipe.name}</span>
                <span className="text-xs text-muted"> · contains {conflictingIngredients.join(', ')}</span>
              </span>
              <Button
                variant="outline"
                disabled={!aiOn || usesLeft === 0 || propose.isPending}
                onClick={() => propose.mutate(recipe.id)}
                aria-label={`Adapt ${recipe.name} for me`}
              >
                {propose.isPending && propose.variables === recipe.id ? 'Asking the AI…' : 'Adapt for me'}
              </Button>
            </li>
          ))}
        </ul>
      )}
      {!preview && !aiOn ? <p className="text-xs text-muted">AI planning is switched off, so recipes cannot be adapted now.</p> : null}
      {!preview && aiOn && usesLeft === 0 ? <p className="text-xs text-muted">You have used all of today's AI plans.</p> : null}
    </section>
  )
}

function Proposal({
  preview,
  busy,
  onSave,
  onDiscard,
}: {
  preview: AdaptationPreview
  busy: boolean
  onSave: () => void
  onDiscard: () => void
}) {
  return (
    <div className="space-y-3 text-sm" role="group" aria-label={`Proposed changes to ${preview.recipeName}`}>
      <p className="font-medium">Proposed changes to {preview.recipeName}</p>
      <ul className="list-disc space-y-1 pl-5">
        {preview.changes.map((change) => (
          <li key={change.ingredientId}>
            {change.replacementName ? `Use ${change.replacementName} instead of ${change.ingredientName}` : `Leave out ${change.ingredientName}`}
          </li>
        ))}
      </ul>
      <table className="w-full max-w-md text-sm">
        <caption className="pb-1 text-left text-xs text-muted">One serving, before and after</caption>
        <thead>
          <tr className="text-left text-xs text-muted">
            <th scope="col" className="py-1 font-normal" />
            <th scope="col" className="py-1 font-normal">
              Original
            </th>
            <th scope="col" className="py-1 font-normal">
              Adapted
            </th>
          </tr>
        </thead>
        <tbody>
          {ROWS.map((row) => (
            <tr key={row.key} className="border-t border-border">
              <th scope="row" className="py-1.5 text-left font-medium">
                {row.label}
              </th>
              <td className="py-1.5">{amount(preview.before.perServing[row.key], row.unit)}</td>
              <td className="py-1.5">{amount(preview.after.perServing[row.key], row.unit)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="text-xs text-muted">
        The steps keep the original ingredient names. Amounts stay as in the original, and the numbers are calculated from the ingredients.
      </p>
      <div className="flex gap-2">
        <Button onClick={onSave} disabled={busy}>
          {busy ? 'Saving…' : 'Save this version'}
        </Button>
        <Button variant="outline" onClick={onDiscard} disabled={busy}>
          Discard
        </Button>
      </div>
    </div>
  )
}
