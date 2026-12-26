import type { Schemas } from '@/services/api/contract'

/** The words for the fixed lists of the API. A value added there and not here fails the type check. */
export type Category = Schemas['MealOffer']['category']
export type Allergen = Schemas['MealOffer']['allergens'][number]
export type Diet = Schemas['MealOffer']['diets'][number]
export type Window = Schemas['SubscriptionView']['windows'][number]
export type Reason = NonNullable<Schemas['WeekMealView']['reason']>
export type MealStatus = Schemas['WeekMealView']['status']
export type Goal = Schemas['DietaryProfile']['goals'][number]
export type Weekday = Schemas['PlanSlotInput']['weekday']

export const CATEGORY: Record<Category, string> = {
  BREAKFAST: 'Breakfast',
  MORNING_DRINK: 'Morning drink',
  LUNCH: 'Lunch',
  AFTERNOON_SNACK: 'Afternoon snack',
  DINNER: 'Dinner',
}

export const WEEKDAY: Record<Weekday, string> = {
  MONDAY: 'Monday',
  TUESDAY: 'Tuesday',
  WEDNESDAY: 'Wednesday',
  THURSDAY: 'Thursday',
  FRIDAY: 'Friday',
  SATURDAY: 'Saturday',
  SUNDAY: 'Sunday',
}

export const WINDOW: Record<Window, string> = {
  EVENING_BEFORE: 'The evening before',
  MORNING: 'In the morning',
  MIDDAY: 'At midday',
}

export const MEAL_STATUS: Record<MealStatus, string> = {
  SCHEDULED: 'Planned',
  SKIPPED: 'Skipped',
  ASSIGNED: 'Planned',
  ACCEPTED: 'A kitchen will cook it',
  IN_PREPARATION: 'Being cooked',
  PACKED: 'Packed',
  OUT_FOR_DELIVERY: 'On the way',
  DELIVERED: 'Delivered',
  FAILED: 'Does not come',
  CANCELLED: 'Cancelled',
}

/** Why a meal does not come, in the customer's words. */
export const REASON: Record<Reason, string> = {
  CUSTOMER: 'You left this out.',
  WISHES: 'This does not fit your food wishes.',
  NOT_AVAILABLE: 'No kitchen near you can cook this on that day.',
  NO_WINDOW: 'None of your delivery times is early enough for this meal.',
  NO_ADDRESS: 'We have no address we can deliver to.',
  NOT_PAID: 'This week was not paid.',
  ENDED: 'Your subscription has ended.',
  SAFETY: 'We stopped this meal for safety.',
  NO_KITCHEN: 'We did not find a kitchen.',
  KITCHEN_FAILED: 'The kitchen could not cook it.',
  NO_COURIER: 'We did not find a delivery partner.',
  DELIVERY_FAILED: 'The delivery failed.',
  CUSTOMER_ABSENT: 'Nobody was there to take the meal.',
}

export const DIET: Record<Diet, string> = { VEGETARIAN: 'Vegetarian', VEGAN: 'Vegan' }

export const GOAL: Record<Goal, string> = {
  HIGH_PROTEIN: 'High in protein',
  HIGH_FIBRE: 'High in fibre',
  LOWER_CALORIE: 'Fewer calories',
  LOWER_CARB: 'Less carbohydrate',
}

export const ALLERGEN: Record<Allergen, string> = {
  CELERY: 'Celery',
  CEREALS_CONTAINING_GLUTEN: 'Cereals with gluten',
  CRUSTACEANS: 'Crustaceans',
  EGGS: 'Eggs',
  FISH: 'Fish',
  LUPIN: 'Lupin',
  MILK: 'Milk',
  MOLLUSCS: 'Molluscs',
  MUSTARD: 'Mustard',
  NUTS: 'Nuts',
  PEANUTS: 'Peanuts',
  SESAME: 'Sesame',
  SOYBEANS: 'Soybeans',
  SULPHITES: 'Sulphites',
}

/** The keys of a word list, in the order they are written above. */
export const keysOf = <K extends string>(words: Record<K, string>) => Object.keys(words) as K[]

/** Chosen values as words, in the fixed order. */
export const listed = <K extends string>(words: Record<K, string>, chosen: readonly K[]) =>
  keysOf(words)
    .filter((key) => chosen.includes(key))
    .map((key) => words[key])
    .join(', ')
