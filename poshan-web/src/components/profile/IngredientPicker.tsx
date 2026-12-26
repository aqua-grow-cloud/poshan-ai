import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { type IngredientOption, searchIngredients } from '@/services/api/profile'

type IngredientPickerProps = { chosen: IngredientOption[]; onChange: (chosen: IngredientOption[]) => void }

/** Finds published ingredients by name and keeps the list of those a person avoids. */
export function IngredientPicker({ chosen, onChange }: IngredientPickerProps) {
  const [search, setSearch] = useState('')
  const matches = useQuery({
    queryKey: ['ingredient-search', search],
    queryFn: ({ signal }) => searchIngredients(search.trim(), signal),
    enabled: search.trim().length >= 2,
  })
  const exclude = (option: IngredientOption) => {
    if (!chosen.some((item) => item.id === option.id)) {
      onChange([...chosen, option])
    }
    setSearch('')
  }

  return (
    <section aria-label="Ingredients I avoid" className="space-y-2">
      <h2 className="text-sm font-medium">Ingredients I avoid</h2>
      {chosen.length > 0 ? (
        <ul className="flex flex-wrap gap-2">
          {chosen.map((item) => (
            <li key={item.id} className="flex items-center gap-2 rounded-full border border-border bg-surface px-3 py-1 text-sm">
              {item.name}
              <button type="button" aria-label={`Remove ${item.name}`} className="text-muted hover:text-foreground" onClick={() => onChange(chosen.filter((other) => other.id !== item.id))}>
                ×
              </button>
            </li>
          ))}
        </ul>
      ) : (
        <p className="text-sm text-muted">Nothing excluded.</p>
      )}
      <div className="space-y-1">
        <label htmlFor="ingredient-search" className="text-xs text-muted">
          Search ingredients to avoid
        </label>
        <input id="ingredient-search" className="h-10 w-full rounded-md border border-border bg-surface px-3 text-sm" value={search} onChange={(e) => setSearch(e.target.value)} />
      </div>
      {search.trim().length >= 2 ? (
        matches.isPending ? (
          <p className="text-sm text-muted">Searching…</p>
        ) : matches.isError ? (
          <p role="alert" className="text-sm text-danger">
            {matches.error.message}
          </p>
        ) : matches.data.length === 0 ? (
          <p className="text-sm text-muted">No ingredient matches.</p>
        ) : (
          <ul className="divide-y divide-border rounded-xl border border-border bg-surface">
            {matches.data.map((option) => (
              <li key={option.id}>
                <button type="button" className="w-full p-2 text-left text-sm hover:bg-background" onClick={() => exclude(option)}>
                  Avoid {option.name}
                </button>
              </li>
            ))}
          </ul>
        )
      ) : null}
    </section>
  )
}
