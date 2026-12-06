import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useNavigate, useParams } from 'react-router'
import { NutritionPanel } from '@/components/recipes/NutritionPanel'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { StatusMessage } from '@/components/ui/status-message'
import { ApiError } from '@/services/api/client'
import { Button } from '@/components/ui/button'
import { describedValues } from '@/components/recipes/attributeValues'
import { deleteAdaptedRecipe, fetchAttributeClasses, fetchRecipe } from './api'

const ALLERGEN_NAMES: Record<string, string> = {
  CELERY: 'celery',
  CEREALS_CONTAINING_GLUTEN: 'cereals containing gluten',
  CRUSTACEANS: 'crustaceans',
  EGGS: 'eggs',
  FISH: 'fish',
  LUPIN: 'lupin',
  MILK: 'milk',
  MOLLUSCS: 'molluscs',
  MUSTARD: 'mustard',
  NUTS: 'nuts',
  PEANUTS: 'peanuts',
  SESAME: 'sesame',
  SOYBEANS: 'soybeans',
  SULPHITES: 'sulphites',
}

export function RecipePage() {
  const { recipeId = '' } = useParams()
  const recipe = useQuery({ queryKey: ['recipe', recipeId], queryFn: ({ signal }) => fetchRecipe(recipeId, signal) })
  const queryClient = useQueryClient()
  const attributeClasses = useQuery({ queryKey: ['attribute-classes'], queryFn: ({ signal }) => fetchAttributeClasses(signal) })
  const navigate = useNavigate()
  const remove = useMutation({
    mutationFn: () => deleteAdaptedRecipe(recipeId),
    onSuccess: async () => {
      // The recipe is also taken out of the person's plans, so what they show is stale.
      await queryClient.invalidateQueries({ queryKey: ['plan'] })
      queryClient.removeQueries({ queryKey: ['recipe', recipeId] })
      await navigate('/recipes')
    },
  })

  return (
    <SignedInShell>
      <div className="space-y-6">
        <Link to="/recipes" className="text-sm text-primary underline-offset-4 hover:underline">
          ← All recipes
        </Link>
        {recipe.isPending ? (
          <StatusMessage title="Loading…">Getting the recipe.</StatusMessage>
        ) : recipe.isError ? (
          recipe.error instanceof ApiError && recipe.error.status === 404 ? (
            <StatusMessage title="This recipe is not available">It may have been withdrawn, or the link is wrong.</StatusMessage>
          ) : (
            <StatusMessage title="We could not load this recipe" tone="danger" role="alert">
              {recipe.error.message}
            </StatusMessage>
          )
        ) : (
          <article className="space-y-8">
            <header className="space-y-1">
              <h1 className="text-2xl font-semibold">{recipe.data.name}</h1>
              <p className="text-sm text-muted">
                {recipe.data.cuisine} · {recipe.data.difficulty.toLowerCase()} · prep {recipe.data.prepMinutes} min, cook{' '}
                {recipe.data.cookMinutes} min · serves {recipe.data.servings}
                {recipe.data.dietTags.length > 0 ? ` · ${recipe.data.dietTags.map((tag) => tag.toLowerCase()).join(', ')}` : ''}
              </p>
              {recipe.data.description ? <p className="pt-2 text-sm">{recipe.data.description}</p> : null}
              {describedValues(attributeClasses.data ?? [], recipe.data.attributeOptionIds).map((attributeClass) => (
                <dl key={attributeClass.id} aria-label={attributeClass.name} className="flex flex-wrap gap-x-4 gap-y-1 pt-2 text-sm">
                  {attributeClass.attributes.map((attribute) => (
                    <div key={attribute.id} className="flex gap-1">
                      <dt className="text-muted">{attribute.name}:</dt>
                      <dd>{attribute.labels.join(', ')}</dd>
                    </div>
                  ))}
                </dl>
              ))}
              {recipe.data.adaptedFrom ? (
                <div className="space-y-2 pt-2">
                  <p className="text-sm font-medium">Adapted for you from {recipe.data.adaptedFrom}. Only you can see it.</p>
                  <p className="text-xs text-muted">The steps below still use the names of the original ingredients.</p>
                  <Button
                    variant="outline"
                    disabled={remove.isPending}
                    onClick={() => {
                      if (window.confirm('Delete your adapted version? It is also taken out of your plans.')) {
                        remove.mutate()
                      }
                    }}
                  >
                    Delete my adapted version
                  </Button>
                  {remove.isError ? (
                    <p role="alert" className="text-sm text-danger">
                      {remove.error.message}
                    </p>
                  ) : null}
                </div>
              ) : null}
            </header>

            <section aria-label="Ingredients" className="space-y-2">
              <h2 className="text-lg font-semibold">Ingredients</h2>
              <ul className="divide-y divide-border rounded-xl border border-border bg-surface">
                {recipe.data.ingredients.map((line, index) => (
                  <li key={`${line.ingredientName}-${index}`} className="flex justify-between gap-3 p-3 text-sm">
                    <span>
                      {line.ingredientName}
                      {line.note ? <span className="text-muted"> ({line.note})</span> : null}
                    </span>
                    <span className="whitespace-nowrap">
                      {line.quantityEstimated ? 'about ' : ''}
                      {line.quantityG.toLocaleString('en-GB', { maximumFractionDigits: 1 })} g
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

            {recipe.data.allergens.length > 0 ? (
              <p className="text-xs text-muted">
                Contains: {recipe.data.allergens.map((allergen) => ALLERGEN_NAMES[allergen] ?? allergen).join(', ')}. This
                is information only. Poshan AI makes no promise about allergy safety.
              </p>
            ) : (
              <p className="text-xs text-muted">No allergens are recorded for this recipe. This is not an allergy-safety promise.</p>
            )}
          </article>
        )}
      </div>
    </SignedInShell>
  )
}
