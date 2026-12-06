import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { categoryOptions } from '@/components/recipes/categoryTree'
import { Button } from '@/components/ui/button'
import type { RecipeDetail } from '@/services/api/catalogue'
import { classifyRecipe, listCategories } from './api'

/** Which categories the recipe sits in. Not part of the review: it can change in any state. */
export function CategoriesSection({ recipe }: { recipe: RecipeDetail }) {
  const queryClient = useQueryClient()
  const categories = useQuery({ queryKey: ['operator', 'categories'], queryFn: ({ signal }) => listCategories(signal) })
  const [chosen, setChosen] = useState<Set<string>>(new Set(recipe.categoryIds))
  const save = useMutation({
    mutationFn: () => classifyRecipe(recipe.id, [...chosen]),
    onSuccess: (updated) => {
      queryClient.setQueryData(['operator', 'recipe', recipe.id], updated)
      void queryClient.invalidateQueries({ queryKey: ['categories'] })
      return queryClient.invalidateQueries({ queryKey: ['operator', 'categories'] })
    },
  })
  const toggle = (id: string) =>
    setChosen((current) => {
      const next = new Set(current)
      if (!next.delete(id)) next.add(id)
      return next
    })
  const unchanged = chosen.size === recipe.categoryIds.length && recipe.categoryIds.every((id) => chosen.has(id))

  return (
    <section aria-label="Categories" className="space-y-2">
      <h2 className="text-lg font-semibold">Categories</h2>
      {categories.isPending ? (
        <p className="text-sm text-muted">Loading…</p>
      ) : categories.isError ? (
        <p role="alert" className="text-sm text-danger">
          {categories.error.message}
        </p>
      ) : categories.data.length === 0 ? (
        <p className="text-sm text-muted">
          There are no categories yet.{' '}
          <Link to="/operator/catalogue/categories" className="text-primary underline-offset-4 hover:underline">
            Add some
          </Link>
          .
        </p>
      ) : (
        <>
          <ul className="space-y-1 text-sm">
            {categoryOptions(categories.data).map((category) => (
              <li key={category.id} style={{ paddingLeft: `${category.depth * 1.25}rem` }}>
                <label className="flex items-center gap-2">
                  <input type="checkbox" checked={chosen.has(category.id)} onChange={() => toggle(category.id)} />
                  {category.name}
                </label>
              </li>
            ))}
          </ul>
          {save.isError ? (
            <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
              {save.error.message}
            </p>
          ) : null}
          {save.isSuccess && unchanged ? <p role="status">Categories saved.</p> : null}
          <Button disabled={save.isPending || unchanged} onClick={() => save.mutate()}>
            Save categories
          </Button>
        </>
      )}
    </section>
  )
}
