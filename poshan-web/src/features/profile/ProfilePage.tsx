import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { Button } from '@/components/ui/button'
import { IngredientPicker } from '@/components/profile/IngredientPicker'
import { AccountTabs } from '@/features/account/AccountTabs'
import { StatusMessage } from '@/components/ui/status-message'
import { type Diet, fetchCuisines, type FoodProfile, type IngredientOption } from '@/services/api/profile'
import { fetchProfile, saveProfile } from './api'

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
  // A new key empties the search field of the picker.
  const [pickerRound, setPickerRound] = useState(0)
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
    setPickerRound((round) => round + 1)
    save.reset()
  }

  const toggleCuisine = (cuisine: string) =>
    setChosenCuisines((current) => (current.includes(cuisine) ? current.filter((item) => item !== cuisine) : [...current, cuisine]))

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

      <IngredientPicker key={pickerRound} chosen={excluded} onChange={setExcluded} />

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
