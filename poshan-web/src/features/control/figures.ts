import type { Figures, MealRecord } from './api'

/** What a meal can be, in the order in which it happens. Every meal is in exactly one of them. */
export const STATES = ['waiting', 'accepted', 'packed', 'onTheWay', 'delivered', 'failed', 'cancelled'] as const
export type State = (typeof STATES)[number]
export type Column = 'confirmed' | State
export const COLUMNS: readonly Column[] = ['confirmed', ...STATES]
export type Counts = Record<Column, number>

const MEALS_IN: Record<State, readonly MealRecord['status'][]> = {
  waiting: ['SCHEDULED', 'ASSIGNED'],
  accepted: ['ACCEPTED', 'IN_PREPARATION'],
  packed: ['PACKED'],
  onTheWay: ['OUT_FOR_DELIVERY'],
  delivered: ['DELIVERED'],
  failed: ['FAILED'],
  cancelled: ['CANCELLED'],
}
export const isIn = (column: Column, meal: MealRecord) =>
  column === 'confirmed' || MEALS_IN[column].includes(meal.status)

export const sum = (figures: readonly Figures[]): Counts =>
  Object.fromEntries(
    COLUMNS.map((column) => [column, figures.reduce((total, item) => total + item[column], 0)]),
  ) as Counts

/** Which share of the paid meals arrived, in whole percent; null while some have no outcome. */
export function deliveredShare({ confirmed, delivered, failed, cancelled }: Counts): number | null {
  // Rounded down: 199 of 200 is not everything.
  return confirmed > 0 && delivered + failed + cancelled === confirmed ? Math.floor((delivered * 100) / confirmed) : null
}

/** A cell that a spreadsheet shows as text and never runs as a formula. */
const cell = (value: string | number) => {
  const written = String(value)
  return `"${(/^[=+\-@\t\r]/.test(written) ? `'${written}` : written).replaceAll('"', '""')}"`
}
export const asCsv = (rows: readonly (readonly (string | number)[])[]) =>
  rows.map((row) => row.map(cell).join(',')).join('\r\n')
