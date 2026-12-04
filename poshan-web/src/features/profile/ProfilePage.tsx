import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { Button } from '@/components/ui/button'
import { AccountTabs } from '@/features/account/AccountTabs'
import { StatusMessage } from '@/components/ui/status-message'
import type { Diet, FoodProfile, IngredientOption } from '@/services/api/profile'
import { fetchCuisines, fetchProfile, saveProfile, searchIngredients } from './api'

const DIETS: { value: Diet; label: string }[] = [
  { value: 'ANY', label: 'I eat anything' },
  { value: 'VEGETARIAN', label: 'Vegetarian' },
  { value: 'VEGAN', label: 'Vegan' },
]

const inputClass = 'h-10 rounded-md border border-border bg-surface px-3 text-sm'

/** What a person likes and avoids. Private: nobody else, not even the operator, can read it. */
export function ProfilePage() {
  const profile = useQuery({ queryKey: ['profile'], queryFn: ({ signal }) => fetchProfile(signal) })

  return (
    <SignedInShell>
      <AccountTabs />
      <div className="space-y-6">
        <div className="space-y-1">
          <h2 className="text-xl font-semibold">Food preferences</h2>
          <p className="text-sm text-muted">
            Only you can see this. Recipes that do not fit are left out of the plans made for you. We do not ask for any
            body data.
          </p>
        </div>
        {profile.isPending ? (
          <StatusMessage title="Loading…">Getting your preferences.</StatusMessage>
        ) : profile.isError ? (
          <StatusMessage title="We could not load your preferences" tone="danger" role="alert">
            {profile.error.message}
          </StatusMessage>
        ) : (
          <ProfileForm initial={profile.data} />
        )}
      </div>
    </SignedInShell>
  )
}

function ProfileForm({ initial }: { initial: FoodProfile }) {
  const queryClient = useQueryClient()
  const cuisines = useQuery({ queryKey: ['cuisines'], queryFn: ({ signal }) => fetchCuisines(signal) })
  const [diet, setDiet] = useState<Diet>(initial.diet)
  const [minutes, setMinutes] = useState(initial.maxCookingMinutes ? String(initial.maxCookingMinutes) : '')
  const [chosenCuisines, setChosenCuisines] = useState<string[]>(initial.cuisines)
  const [excluded, setExcluded] = useState<IngredientOption[]>(initial.excludedIngredients)
  const [search, setSearch] = useState('')
  const matches = useQuery({
    queryKey: ['ingredient-search', search],
    queryFn: ({ signal }) => searchIngredients(search.trim(), signal),
    enabled: search.trim().length >= 2,
  })
  const save = useMutation({
    mutationFn: saveProfile,
    onSuccess: (saved) => queryClient.setQueryData(['profile'], saved),
  })

  const minutesNumber = minutes.trim() === '' ? null : Number.parseInt(minutes, 10)
  const minutesInvalid = minutesNumber !== null && (!Number.isFinite(minutesNumber) || minutesNumber < 5 || minutesNumber > 480)

  function submit(event: FormEvent) {
    event.preventDefault()
    if (minutesInvalid) return
    save.mutate({ diet, maxCookingMinutes: minutesNumber, cuisines: chosenCuisines, excludedIngredientIds: excluded.map((item) => item.id) })
  }

  /** Puts the form back to the defaults (any diet, no limit, nothing excluded). Nothing is saved until Save. */
  const resetToDefaults = () => {
    setDiet('ANY')
    setMinutes('')
    setChosenCuisines([])
    setExcluded([])
    setSearch('')
    save.reset()
  }

  const toggleCuisine = (cuisine: string) =>
    setChosenCuisines((current) => (current.includes(cuisine) ? current.filter((item) => item !== cuisine) : [...current, cuisine]))
  const exclude = (option: IngredientOption) => {
    setExcluded((current) => (current.some((item) => item.id === option.id) ? current : [...current, option]))
    setSearch('')
  }

  return (
    <form onSubmit={submit} className="max-w-xl space-y-6" aria-label="Food preferences">
      <div className="space-y-1">
        <label htmlFor="diet" className="text-sm font-medium">
          Diet
        </label>
        <select id="diet" className={`${inputClass} w-full`} value={diet} onChange={(e) => setDiet(e.target.value as Diet)}>
          {DIETS.map((option) => (
            <option key={option.value} value={option.value}>
              {option.label}
            </option>
          ))}
        </select>
      </div>

      <div className="space-y-1">
        <label htmlFor="max-minutes" className="text-sm font-medium">
          Longest I want to spend cooking (minutes, optional)
        </label>
        <input id="max-minutes" inputMode="numeric" className={`${inputClass} w-32`} value={minutes} onChange={(e) => setMinutes(e.target.value)} aria-invalid={minutesInvalid || undefined} />
        {minutesInvalid ? <p className="text-xs text-danger">Enter a number from 5 to 480, or leave it empty.</p> : null}
      </div>

      <fieldset className="space-y-2">
        <legend className="text-sm font-medium">Cuisines I like</legend>
        {cuisines.isPending ? (
          <p className="text-sm text-muted">Loading…</p>
        ) : !cuisines.data || cuisines.data.length === 0 ? (
          <p className="text-sm text-muted">No cuisines to choose from yet.</p>
        ) : (
          <div className="flex flex-wrap gap-4">
            {cuisines.data.map((cuisine) => (
              <label key={cuisine} className="flex items-center gap-2 text-sm">
                <input type="checkbox" checked={chosenCuisines.includes(cuisine)} onChange={() => toggleCuisine(cuisine)} />
                {cuisine}
              </label>
            ))}
          </div>
        )}
        <p className="text-xs text-muted">Leave all unticked to see every cuisine.</p>
      </fieldset>

      <section aria-label="Ingredients I avoid" className="space-y-2">
        <h2 className="text-sm font-medium">Ingredients I avoid</h2>
        {excluded.length > 0 ? (
          <ul className="flex flex-wrap gap-2">
            {excluded.map((item) => (
              <li key={item.id} className="flex items-center gap-2 rounded-full border border-border bg-surface px-3 py-1 text-sm">
                {item.name}
                <button type="button" aria-label={`Remove ${item.name}`} className="text-muted hover:text-foreground" onClick={() => setExcluded((current) => current.filter((other) => other.id !== item.id))}>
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
          <input id="ingredient-search" className={`${inputClass} w-full`} value={search} onChange={(e) => setSearch(e.target.value)} />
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

      {save.isError ? (
        <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
          {save.error.message}
        </p>
      ) : null}
      {save.isSuccess ? (
        <p role="status" className="rounded-md border border-primary/40 p-3 text-sm">
          Saved.
        </p>
      ) : null}
      <div className="flex gap-2">
        <Button type="submit" disabled={save.isPending || minutesInvalid}>
          {save.isPending ? 'Saving…' : 'Save preferences'}
        </Button>
        <Button type="button" variant="outline" onClick={resetToDefaults}>
          Reset to defaults
        </Button>
      </div>
    </form>
  )
}
