import type { MealSlot } from '@/services/api/mealplan'

export const SLOTS: { slot: MealSlot; label: string; icon: string }[] = [
  { slot: 'BREAKFAST', label: 'Breakfast', icon: '🌅' },
  { slot: 'LUNCH', label: 'Lunch', icon: '🍛' },
  { slot: 'DINNER', label: 'Dinner', icon: '🌙' },
  { slot: 'SNACK', label: 'Snack', icon: '🍎' },
]
