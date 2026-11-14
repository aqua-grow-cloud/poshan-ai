import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { StatusActions, StatusBadge } from '@/components/recipes/StatusActions'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { StatusMessage } from '@/components/ui/status-message'
import { fetchIngredientForReview, moveIngredient } from './api'

const VALUES = [
  { label: 'Energy', key: 'kcal', unit: 'kcal' },
  { label: 'Protein', key: 'proteinG', unit: 'g' },
  { label: 'Carbohydrate', key: 'carbsG', unit: 'g' },
  { label: 'Fat', key: 'fatG', unit: 'g' },
  { label: 'Fibre', key: 'fibreG', unit: 'g' },
] as const

/** Review one ingredient: its composition per 100 g and where it comes from, and the moves the operator may make. */
export function OperatorIngredientPage() {
  const { ingredientId = '' } = useParams()
  const queryClient = useQueryClient()
  const key = ['operator', 'ingredient', ingredientId] as const
  const ingredient = useQuery({ queryKey: key, queryFn: ({ signal }) => fetchIngredientForReview(ingredientId, signal) })
  const move = useMutation({
    mutationFn: (to: Parameters<typeof moveIngredient>[1]) => moveIngredient(ingredientId, to),
    onSuccess: (updated) => {
      queryClient.setQueryData(key, updated)
      return queryClient.invalidateQueries({ queryKey: ['operator', 'ingredients'] })
    },
  })

  return (
    <SignedInShell>
      <div className="space-y-6">
        <Link to="/operator/catalogue" className="text-sm text-primary underline-offset-4 hover:underline">
          ← Catalogue
        </Link>
        {ingredient.isPending ? (
          <StatusMessage title="Loading…">Getting the ingredient.</StatusMessage>
        ) : ingredient.isError ? (
          <StatusMessage title="We could not load this ingredient" tone="danger" role="alert">
            {ingredient.error.message}
          </StatusMessage>
        ) : (
          <div className="space-y-8">
            <header className="space-y-2">
              <div className="flex flex-wrap items-center gap-3">
                <h1 className="text-2xl font-semibold">{ingredient.data.name}</h1>
                <StatusBadge status={ingredient.data.status} />
              </div>
              <p className="text-sm text-muted">
                {ingredient.data.key} · {ingredient.data.groceryCategory} · {ingredient.data.purchaseChannel === 'INDIAN_STORE' ? 'Indian store' : 'supermarket'} ·{' '}
                {ingredient.data.dietClass.toLowerCase()}
                {ingredient.data.germanShelfName ? ` · German: ${ingredient.data.germanShelfName}` : ''}
              </p>
              <StatusActions status={ingredient.data.status} busy={move.isPending} onMove={(to) => move.mutate(to)} />
              {move.isError ? (
                <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
                  {move.error.message}
                </p>
              ) : null}
            </header>

            {ingredient.data.warnings.length > 0 ? (
              <section aria-label="Needs attention" className="space-y-2">
                <h2 className="text-lg font-semibold">Needs attention</h2>
                <ul className="list-disc space-y-1 pl-5 text-sm">
                  {ingredient.data.warnings.map((warning, index) => (
                    <li key={index}>{warning}</li>
                  ))}
                </ul>
              </section>
            ) : null}

            <section aria-label="Composition" className="space-y-2">
              <h2 className="text-lg font-semibold">Composition per 100 g</h2>
              {ingredient.data.composition ? (
                <>
                  <table className="w-full max-w-sm text-sm">
                    <tbody>
                      {VALUES.map((value) => {
                        const amount = ingredient.data.composition?.[value.key]
                        return (
                          <tr key={value.key} className="border-t border-border">
                            <th scope="row" className="py-1.5 text-left font-medium">
                              {value.label}
                            </th>
                            <td className="py-1.5">{amount === null || amount === undefined ? 'Missing' : `${amount} ${value.unit}`}</td>
                          </tr>
                        )
                      })}
                    </tbody>
                  </table>
                  <p className="text-xs text-muted">
                    Source: {ingredient.data.composition.sourceName} {ingredient.data.composition.sourceVersion}, record{' '}
                    {ingredient.data.composition.sourceRecordRef}
                  </p>
                </>
              ) : (
                <p className="text-sm text-muted">There is no composition data for this ingredient.</p>
              )}
            </section>

            {ingredient.data.allergens.length > 0 ? (
              <p className="text-sm">Allergens (information only): {ingredient.data.allergens.map((a) => a.toLowerCase().replaceAll('_', ' ')).join(', ')}</p>
            ) : null}
          </div>
        )}
      </div>
    </SignedInShell>
  )
}
