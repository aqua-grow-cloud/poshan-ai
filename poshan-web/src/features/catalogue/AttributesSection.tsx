import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Button } from '@/components/ui/button'
import type { RecipeDetail } from '@/services/api/catalogue'
import { describeRecipe, listCategories } from './api'
import { fetchAttributeClasses } from '@/features/recipes/api'

/** The categories a recipe sits in and every category above them: a class attached to any of these applies. */
function reachedCategories(categories: { id: string; parentId?: string | null | undefined }[], ids: string[]) {
  const parentOf = new Map(categories.map((category) => [category.id, category.parentId ?? null]))
  const reached = new Set<string>()
  for (const id of ids) {
    for (let current: string | null | undefined = id; current && !reached.has(current); current = parentOf.get(current)) {
      reached.add(current)
    }
  }
  return reached
}

/** Which values the recipe carries, for the classes that apply to its categories. Not part of the review. */
export function AttributesSection({ recipe }: { recipe: RecipeDetail }) {
  const queryClient = useQueryClient()
  const classes = useQuery({ queryKey: ['attribute-classes'], queryFn: ({ signal }) => fetchAttributeClasses(signal) })
  const categories = useQuery({ queryKey: ['operator', 'categories'], queryFn: ({ signal }) => listCategories(signal) })
  const [chosen, setChosen] = useState<Set<string>>(new Set(recipe.attributeOptionIds))
  const save = useMutation({
    mutationFn: () => describeRecipe(recipe.id, [...chosen]),
    onSuccess: (updated) => {
      queryClient.setQueryData(['operator', 'recipe', recipe.id], updated)
      return queryClient.invalidateQueries({ queryKey: ['recipes'] })
    },
  })
  const unchanged = chosen.size === recipe.attributeOptionIds.length && recipe.attributeOptionIds.every((id) => chosen.has(id))
  const reached = reachedCategories(categories.data ?? [], recipe.categoryIds)
  const applicable = (classes.data ?? []).filter((attributeClass) => attributeClass.categoryIds.some((id) => reached.has(id)))

  const pick = (optionIds: string[], optionId: string, several: boolean) =>
    setChosen((current) => {
      const next = new Set(current)
      if (several) {
        if (!next.delete(optionId)) next.add(optionId)
      } else {
        const had = next.has(optionId)
        optionIds.forEach((id) => next.delete(id))
        if (!had) next.add(optionId)
      }
      return next
    })

  if (classes.isPending || categories.isPending) return null
  return (
    <section aria-label="Attributes" className="space-y-2">
      <h2 className="text-lg font-semibold">Attributes</h2>
      {applicable.length === 0 ? (
        <p className="text-sm text-muted">No attribute class is attached to this recipe&apos;s categories.</p>
      ) : (
        <>
          {applicable.map((attributeClass) => (
            <div key={attributeClass.id} className="space-y-2">
              <h3 className="text-sm font-semibold">{attributeClass.name}</h3>
              {attributeClass.attributes.map((attribute) => {
                const optionIds = attribute.options.map((option) => option.id)
                return (
                  <fieldset key={attribute.id} className="space-y-1">
                    <legend className="text-sm font-medium">{attribute.name}</legend>
                    <div className="flex flex-wrap gap-x-4">
                      {attribute.options.map((option) => (
                        <label key={option.id} className="flex items-center gap-1 text-sm">
                          <input
                            type="checkbox"
                            checked={chosen.has(option.id)}
                            onChange={() => pick(optionIds, option.id, attribute.kind === 'MULTI')}
                          />
                          {option.label}
                        </label>
                      ))}
                    </div>
                  </fieldset>
                )
              })}
            </div>
          ))}
          {save.isError ? (
            <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
              {save.error.message}
            </p>
          ) : null}
          {save.isSuccess && unchanged ? <p role="status">Attributes saved.</p> : null}
          <Button disabled={save.isPending || unchanged} onClick={() => save.mutate()}>
            Save attributes
          </Button>
        </>
      )}
    </section>
  )
}
