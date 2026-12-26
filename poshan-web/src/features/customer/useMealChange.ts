import { useMutation, useQueryClient } from '@tanstack/react-query'
import { skipDay, skipMeal, swapMeal, takeBackSkip, weekKey } from './api'

type MealChange = { kind: 'skip' | 'take-back' | 'skip-day'; mealId: string } | { kind: 'swap'; mealId: string; wanted: string }

const send = (change: MealChange) => {
  switch (change.kind) {
    case 'skip':
      return skipMeal(change.mealId)
    case 'take-back':
      return takeBackSkip(change.mealId)
    case 'skip-day':
      return skipDay(change.mealId)
    case 'swap':
      return swapMeal(change.mealId, change.wanted)
  }
}

/** Changes a week. It is loaded again also after a refusal, which usually means that it is fixed by now. */
export function useMealChange() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: send,
    onSettled: () => queryClient.invalidateQueries({ queryKey: weekKey }),
  })
}
