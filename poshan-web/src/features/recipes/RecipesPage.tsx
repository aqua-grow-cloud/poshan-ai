import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { StatusMessage } from '@/components/ui/status-message'
import { categoryOptions } from '@/components/recipes/categoryTree'
import { fetchAttributeClasses, fetchCategories, NO_FILTERS, type RecipeFilters, searchRecipes } from './api'

const DIETS: { value: RecipeFilters['diet']; label: string }[] = [
  { value: '', label: 'Any diet' },
  { value: 'VEGETARIAN', label: 'Vegetarian' },
  { value: 'VEGAN', label: 'Vegan' },
]

const inputClass = 'h-10 rounded-md border border-border bg-surface px-3 text-sm'

export function RecipesPage() {
  const [filters, setFilters] = useState<RecipeFilters>(NO_FILTERS)
  const recipes = useQuery({
    queryKey: ['recipes', filters],
    queryFn: ({ signal }) => searchRecipes(filters, signal),
  })
  const categories = useQuery({ queryKey: ['categories'], queryFn: ({ signal }) => fetchCategories(signal) })
  const attributeClasses = useQuery({ queryKey: ['attribute-classes'], queryFn: ({ signal }) => fetchAttributeClasses(signal) })
  const attributes = (attributeClasses.data ?? []).flatMap((attributeClass) => attributeClass.attributes)
  const toggleValue = (optionId: string) =>
    setFilters((current) => ({
      ...current,
      attributes: current.attributes.includes(optionId)
        ? current.attributes.filter((id) => id !== optionId)
        : [...current.attributes, optionId],
    }))
  const change = <K extends keyof RecipeFilters>(key: K, value: RecipeFilters[K]) =>
    setFilters((current) => ({ ...current, [key]: value }))

  return (
    <SignedInShell>
      <div className="space-y-6">
        <h1 className="text-2xl font-semibold">Recipes</h1>
        <form role="search" aria-label="Find recipes" className="flex flex-wrap items-end gap-3" onSubmit={(e) => e.preventDefault()}>
          <div className="space-y-1">
            <label htmlFor="recipe-q" className="text-sm font-medium">
              Name
            </label>
            <input id="recipe-q" className={`${inputClass} w-48`} value={filters.q} onChange={(e) => change('q', e.target.value)} />
          </div>
          <div className="space-y-1">
            <label htmlFor="recipe-cuisine" className="text-sm font-medium">
              Cuisine
            </label>
            <input id="recipe-cuisine" className={`${inputClass} w-40`} value={filters.cuisine} onChange={(e) => change('cuisine', e.target.value)} />
          </div>
          {categories.data && categories.data.length > 0 ? (
            <div className="space-y-1">
              <label htmlFor="recipe-category" className="text-sm font-medium">
                Category
              </label>
              <select id="recipe-category" className={inputClass} value={filters.category} onChange={(e) => change('category', e.target.value)}>
                <option value="">Any category</option>
                {categoryOptions(categories.data).map((option) => (
                  <option key={option.id} value={option.id}>
                    {'\u00a0\u00a0'.repeat(option.depth)}
                    {option.name} ({option.recipeCount})
                  </option>
                ))}
              </select>
            </div>
          ) : null}
          <div className="space-y-1">
            <label htmlFor="recipe-diet" className="text-sm font-medium">
              Diet
            </label>
            <select id="recipe-diet" className={inputClass} value={filters.diet} onChange={(e) => change('diet', e.target.value as RecipeFilters['diet'])}>
              {DIETS.map((diet) => (
                <option key={diet.value} value={diet.value}>
                  {diet.label}
                </option>
              ))}
            </select>
          </div>
          <div className="space-y-1">
            <label htmlFor="recipe-minutes" className="text-sm font-medium">
              Ready within (minutes)
            </label>
            <input id="recipe-minutes" inputMode="numeric" className={`${inputClass} w-28`} value={filters.maxMinutes} onChange={(e) => change('maxMinutes', e.target.value)} />
          </div>
          {attributes.length > 0 ? (
            <div className="flex w-full flex-wrap gap-x-6 gap-y-3">
              {attributes.map((attribute) => (
                <fieldset key={attribute.id} className="space-y-1">
                  <legend className="text-sm font-medium">{attribute.name}</legend>
                  <div className="flex flex-wrap gap-x-3">
                    {attribute.options.map((option) => (
                      <label key={option.id} className="flex items-center gap-1 text-sm">
                        <input type="checkbox" checked={filters.attributes.includes(option.id)} onChange={() => toggleValue(option.id)} />
                        {option.label}
                      </label>
                    ))}
                  </div>
                </fieldset>
              ))}
            </div>
          ) : null}
        </form>

        {recipes.isPending ? (
          <StatusMessage title="Loading…">Getting the recipes.</StatusMessage>
        ) : recipes.isError ? (
          <StatusMessage title="We could not load the recipes" tone="danger" role="alert">
            {recipes.error.message}
          </StatusMessage>
        ) : recipes.data.length === 0 ? (
          <StatusMessage title="No recipes found">
            {filters === NO_FILTERS || JSON.stringify(filters) === JSON.stringify(NO_FILTERS)
              ? 'No recipes are published yet.'
              : 'Try fewer or different filters.'}
          </StatusMessage>
        ) : (
          <ul className="grid gap-3 sm:grid-cols-2">
            {recipes.data.map((recipe) => (
              <li key={recipe.id}>
                <Link to={`/recipes/${recipe.id}`} className="block space-y-1 rounded-xl border border-border bg-surface p-4 hover:bg-background">
                  <p className="font-medium">{recipe.name}</p>
                  <p className="text-xs text-muted">
                    {recipe.cuisine} · {recipe.totalMinutes} min · serves {recipe.servings}
                    {recipe.dietTags.length > 0 ? ` · ${recipe.dietTags.map((tag) => tag.toLowerCase()).join(', ')}` : ''}
                  </p>
                  <p className="text-sm">
                    {recipe.kcalPerServing === null || recipe.kcalPerServing === undefined
                      ? 'Energy not available'
                      : `${recipe.approximate ? '≈ ' : ''}${recipe.kcalPerServing.toLocaleString('en-GB', { maximumFractionDigits: 1 })} kcal per serving`}
                  </p>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </div>
    </SignedInShell>
  )
}
