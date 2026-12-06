import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { NutritionPanel } from '@/components/recipes/NutritionPanel'
import { StatusActions, StatusBadge } from '@/components/recipes/StatusActions'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { StatusMessage } from '@/components/ui/status-message'
import { AttributesSection } from './AttributesSection'
import { CategoriesSection } from './CategoriesSection'
import { fetchRecipeForReview, moveRecipe } from './api'

/** Review one recipe: what it contains, what needs attention, and the moves the operator may make. */
export function OperatorRecipePage() {
  const { recipeId = '' } = useParams()
  const queryClient = useQueryClient()
  const key = ['operator', 'recipe', recipeId] as const
  const recipe = useQuery({ queryKey: key, queryFn: ({ signal }) => fetchRecipeForReview(recipeId, signal) })
  const move = useMutation({
    mutationFn: (to: Parameters<typeof moveRecipe>[1]) => moveRecipe(recipeId, to),
    onSuccess: (updated) => {
      queryClient.setQueryData(key, updated)
      return queryClient.invalidateQueries({ queryKey: ['operator', 'recipes'] })
    },
  })

  return (
    <SignedInShell>
      <div className="space-y-6">
        <Link to="/operator/catalogue" className="text-sm text-primary underline-offset-4 hover:underline">
          ← Catalogue
        </Link>
        {recipe.isPending ? (
          <StatusMessage title="Loading…">Getting the recipe.</StatusMessage>
        ) : recipe.isError ? (
          <StatusMessage title="We could not load this recipe" tone="danger" role="alert">
            {recipe.error.message}
          </StatusMessage>
        ) : (
          <div className="space-y-8">
            <header className="space-y-2">
              <div className="flex flex-wrap items-center gap-3">
                <h1 className="text-2xl font-semibold">{recipe.data.name}</h1>
                <StatusBadge status={recipe.data.status} />
              </div>
              <p className="text-sm text-muted">
                {recipe.data.key} · {recipe.data.kind.toLowerCase().replace('_', ' ')} · {recipe.data.cuisine} · prep {recipe.data.prepMinutes} min, cook {recipe.data.cookMinutes} min ·
                serves {recipe.data.servings}
                {recipe.data.dietTags.length > 0 ? ` · ${recipe.data.dietTags.map((tag) => tag.toLowerCase()).join(', ')}` : ''}
              </p>
              <StatusActions status={recipe.data.status} busy={move.isPending} onMove={(to) => move.mutate(to)} />
              {move.isError ? (
                <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
                  {move.error.message}
                </p>
              ) : null}
            </header>

            {recipe.data.warnings.length > 0 ? (
              <section aria-label="Needs attention" className="space-y-2">
                <h2 className="text-lg font-semibold">Needs attention</h2>
                <ul className="list-disc space-y-1 pl-5 text-sm">
                  {recipe.data.warnings.map((warning, index) => (
                    <li key={index}>{warning}</li>
                  ))}
                </ul>
              </section>
            ) : null}

            <CategoriesSection recipe={recipe.data} />
            <AttributesSection recipe={recipe.data} />

            <section aria-label="Ingredients" className="space-y-2">
              <h2 className="text-lg font-semibold">Ingredients</h2>
              <ul className="divide-y divide-border rounded-xl border border-border bg-surface">
                {recipe.data.ingredients.map((line) => (
                  <li key={`${line.ingredientId}-${line.quantityG}`} className="flex items-center justify-between gap-3 p-3 text-sm">
                    <Link to={`/operator/ingredients/${line.ingredientId}`} className="underline-offset-4 hover:underline">
                      {line.ingredientName}
                    </Link>
                    <span className="flex items-center gap-3">
                      {line.quantityEstimated ? 'about ' : ''}
                      {line.quantityG} g
                      <StatusBadge status={line.ingredientStatus} />
                    </span>
                  </li>
                ))}
              </ul>
            </section>

            <section aria-label="Method" className="space-y-2">
              <h2 className="text-lg font-semibold">Method</h2>
              <ol className="list-decimal space-y-2 pl-5 text-sm">
                {recipe.data.steps.map((step, index) => (
                  <li key={index}>{step}</li>
                ))}
              </ol>
            </section>

            <NutritionPanel nutrition={recipe.data.nutrition} servings={recipe.data.servings} />
          </div>
        )}
      </div>
    </SignedInShell>
  )
}
