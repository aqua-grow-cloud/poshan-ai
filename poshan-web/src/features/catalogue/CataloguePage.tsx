import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type ChangeEvent, useState } from 'react'
import { Link } from 'react-router'
import { StatusBadge } from '@/components/recipes/StatusActions'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { StatusMessage } from '@/components/ui/status-message'
import type { ImportReport, ReviewStatus } from '@/services/api/catalogue'
import { importCatalogue, listIngredients, listRecipes } from './api'

const selectClass = 'h-10 rounded-md border border-border bg-surface px-3 text-sm'

export function CataloguePage() {
  const queryClient = useQueryClient()
  const [status, setStatus] = useState<ReviewStatus | ''>('')
  const [fileProblem, setFileProblem] = useState<string | null>(null)
  const recipes = useQuery({ queryKey: ['operator', 'recipes', status], queryFn: ({ signal }) => listRecipes(status, signal) })
  const ingredients = useQuery({
    queryKey: ['operator', 'ingredients', status],
    queryFn: ({ signal }) => listIngredients(status, signal),
  })
  const upload = useMutation({
    mutationFn: importCatalogue,
    onSuccess: (report) => (report.applied ? queryClient.invalidateQueries({ queryKey: ['operator'] }) : undefined),
  })

  async function chooseFile(event: ChangeEvent<HTMLInputElement>) {
    const file = event.target.files?.[0]
    event.target.value = ''
    setFileProblem(null)
    upload.reset()
    if (!file) return
    let content: unknown
    try {
      content = JSON.parse(await file.text())
    } catch {
      setFileProblem('This file is not valid JSON, so nothing was sent.')
      return
    }
    upload.mutate(content)
  }

  return (
    <SignedInShell>
      <div className="space-y-8">
        <h1 className="text-2xl font-semibold">Catalogue</h1>

        <section aria-label="Import" className="space-y-3">
          <h2 className="text-lg font-semibold">Import a file</h2>
          <p className="text-sm text-muted">
            Everything in the file arrives as a draft. The file is applied whole or not at all, and a reviewed or published
            item is never changed by an import.
          </p>
          <div className="space-y-1">
            <label htmlFor="catalogue-file" className="text-sm font-medium">
              Catalogue file (.json)
            </label>
            <input id="catalogue-file" type="file" accept="application/json,.json" onChange={(e) => void chooseFile(e)} disabled={upload.isPending} className="block text-sm" />
          </div>
          {fileProblem ? (
            <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
              {fileProblem}
            </p>
          ) : null}
          {upload.isPending ? <p role="status" className="text-sm text-muted">Importing…</p> : null}
          {upload.isError ? (
            <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
              {upload.error.message}
            </p>
          ) : null}
          {upload.data ? <ReportView report={upload.data} /> : null}
        </section>

        <section aria-label="Review" className="space-y-4">
          <div className="flex flex-wrap items-end justify-between gap-3">
            <h2 className="text-lg font-semibold">Review</h2>
            <div className="space-y-1">
              <label htmlFor="catalogue-status" className="text-sm font-medium">
                Show
              </label>
              <select id="catalogue-status" className={selectClass} value={status} onChange={(e) => setStatus(e.target.value as ReviewStatus | '')}>
                <option value="">All</option>
                <option value="DRAFT">Drafts</option>
                <option value="REVIEWED">Reviewed</option>
                <option value="PUBLISHED">Published</option>
              </select>
            </div>
          </div>

          <h3 className="font-medium">Recipes</h3>
          {recipes.isPending ? (
            <StatusMessage title="Loading…">Getting the recipes.</StatusMessage>
          ) : recipes.isError ? (
            <StatusMessage title="We could not load the recipes" tone="danger" role="alert">
              {recipes.error.message}
            </StatusMessage>
          ) : recipes.data.length === 0 ? (
            <p className="text-sm text-muted">No recipes here.</p>
          ) : (
            <ul className="divide-y divide-border rounded-xl border border-border bg-surface">
              {recipes.data.map((recipe) => (
                <li key={recipe.id}>
                  <Link to={`/operator/recipes/${recipe.id}`} className="flex items-center justify-between gap-2 p-3 text-sm hover:bg-background">
                    <span className="font-medium">{recipe.name}</span>
                    <span className="flex items-center gap-3 text-xs text-muted">
                      {recipe.cuisine} · {recipe.totalMinutes} min
                      <StatusBadge status={recipe.status} />
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
          )}

          <h3 className="font-medium">Ingredients</h3>
          {ingredients.isPending ? (
            <StatusMessage title="Loading…">Getting the ingredients.</StatusMessage>
          ) : ingredients.isError ? (
            <StatusMessage title="We could not load the ingredients" tone="danger" role="alert">
              {ingredients.error.message}
            </StatusMessage>
          ) : ingredients.data.length === 0 ? (
            <p className="text-sm text-muted">No ingredients here.</p>
          ) : (
            <ul className="divide-y divide-border rounded-xl border border-border bg-surface">
              {ingredients.data.map((ingredient) => (
                <li key={ingredient.id}>
                  <Link to={`/operator/ingredients/${ingredient.id}`} className="flex items-center justify-between gap-2 p-3 text-sm hover:bg-background">
                    <span className="font-medium">{ingredient.name}</span>
                    <span className="flex items-center gap-3 text-xs text-muted">
                      {ingredient.dietClass.toLowerCase()}
                      <StatusBadge status={ingredient.status} />
                    </span>
                  </Link>
                </li>
              ))}
            </ul>
          )}
        </section>
      </div>
    </SignedInShell>
  )
}

function ReportView({ report }: { report: ImportReport }) {
  if (report.applied) {
    return (
      <p role="status" className="rounded-md border border-primary/40 p-3 text-sm">
        Imported: {report.ingredientsCreated} ingredients created, {report.ingredientsUpdated} updated; {report.recipesCreated}{' '}
        recipes created, {report.recipesUpdated} updated.
      </p>
    )
  }
  return (
    <div role="alert" className="space-y-2 rounded-md border border-danger/40 p-3 text-sm">
      <p className="font-medium text-danger">Nothing was imported. Fix these problems and try again:</p>
      <ul className="list-disc space-y-1 pl-5">
        {report.problems.map((problem, index) => (
          <li key={index}>{problem}</li>
        ))}
      </ul>
    </div>
  )
}
