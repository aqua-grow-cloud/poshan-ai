import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { IngredientPicker } from '@/components/profile/IngredientPicker'
import { Button } from '@/components/ui/button'
import { fetchCuisines } from '@/services/api/profile'
import { saveWishes, type Wishes, wishesKey } from './api'
import { Checkbox, Notice } from '@/components/ui/parts'
import { text } from './text'
import { DIET, GOAL, keysOf } from '@/components/words/words'

const words = text.wishes
const toggled = <T,>(list: readonly T[], item: T) =>
  list.includes(item) ? list.filter((other) => other !== item) : [...list, item]

export function WishesForm({ initial, onSaved }: { initial: Wishes; onSaved?: () => void }) {
  const queryClient = useQueryClient()
  const cuisines = useQuery({ queryKey: ['cuisines'], queryFn: ({ signal }) => fetchCuisines(signal) })
  const [diet, setDiet] = useState(initial.diet ?? null)
  const [excluded, setExcluded] = useState(initial.excludedIngredients)
  const [liked, setLiked] = useState(initial.cuisines)
  const [goals, setGoals] = useState(initial.goals)
  const save = useMutation({
    mutationFn: () =>
      saveWishes({
        ...(diet ? { diet } : {}),
        excludedIngredientIds: excluded.map((item) => item.id),
        cuisines: liked,
        goals,
      }),
    onSuccess: (saved) => {
      queryClient.setQueryData(wishesKey, saved)
      onSaved?.()
    },
  })

  return (
    <form
      aria-label={words.title}
      className="max-w-xl space-y-6"
      onSubmit={(event) => {
        event.preventDefault()
        save.mutate()
      }}
    >
      <p className="rounded-md border border-border bg-background p-3 text-sm">{words.notProtection}</p>
      <fieldset>
        <legend className="text-sm font-medium">{words.diet}</legend>
        {[null, ...keysOf(DIET)].map((option) => (
          <Checkbox
            key={option ?? 'any'}
            type="radio"
            name="diet"
            label={option ? DIET[option] : words.anyDiet}
            checked={diet === option}
            onChange={() => setDiet(option)}
          />
        ))}
      </fieldset>
      <IngredientPicker chosen={excluded} onChange={setExcluded} />
      {cuisines.data && cuisines.data.length > 0 ? (
        <fieldset>
          <legend className="text-sm font-medium">{words.cuisines}</legend>
          {cuisines.data.map((cuisine) => (
            <Checkbox
              key={cuisine}
              label={cuisine}
              checked={liked.includes(cuisine)}
              onChange={() => setLiked(toggled(liked, cuisine))}
            />
          ))}
        </fieldset>
      ) : null}
      <fieldset>
        <legend className="text-sm font-medium">{words.goals}</legend>
        {keysOf(GOAL).map((goal) => (
          <Checkbox
            key={goal}
            label={GOAL[goal]}
            checked={goals.includes(goal)}
            onChange={() => setGoals(toggled(goals, goal))}
          />
        ))}
      </fieldset>
      {save.isError ? <Notice tone="danger">{save.error.message}</Notice> : null}
      <Button type="submit" size="lg" disabled={save.isPending}>
        {save.isPending ? text.common.saving : words.save}
      </Button>
    </form>
  )
}
