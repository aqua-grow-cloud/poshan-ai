import { useQuery } from '@tanstack/react-query'
import { Link } from 'react-router'
import { Button } from '@/components/ui/button'
import { fetchRecipe } from '@/features/recipes/api'
import type { MealSlot, PlanDay, PlanEntry } from '@/services/api/mealplan'
import { formatDay } from './dates'
import { SLOTS } from './slots'

function number(value: number | null | undefined, unit: string): string {
  return value === null || value === undefined ? 'not available' : `${value.toLocaleString('en-GB', { maximumFractionDigits: 1 })} ${unit}`
}

/** One chosen day: a card for each meal, with what to cook, and the day's nutrition underneath. */
export function DayView({
  day,
  editable,
  busy,
  onPick,
  onRemove,
}: {
  day: PlanDay
  editable: boolean
  busy: boolean
  onPick: (slot: MealSlot) => void
  onRemove: (slot: MealSlot) => void
}) {
  return (
    <section aria-label={formatDay(day.date)} className="space-y-4">
      <h2 className="text-lg font-semibold">{formatDay(day.date)}</h2>
      <div className="grid gap-4 md:grid-cols-2">
        {SLOTS.map(({ slot, label, icon }) => (
          <MealCard
            key={slot}
            date={day.date}
            slot={slot}
            label={label}
            icon={icon}
            entry={day.entries.find((candidate) => candidate.slot === slot)}
            editable={editable}
            busy={busy}
            onPick={onPick}
            onRemove={onRemove}
          />
        ))}
      </div>
      <DayTotals day={day} />
    </section>
  )
}

function MealCard({
  date,
  slot,
  label,
  icon,
  entry,
  editable,
  busy,
  onPick,
  onRemove,
}: {
  date: string
  slot: MealSlot
  label: string
  icon: string
  entry: PlanEntry | undefined
  editable: boolean
  busy: boolean
  onPick: (slot: MealSlot) => void
  onRemove: (slot: MealSlot) => void
}) {
  const recipe = entry?.available ? entry.recipe : undefined
  return (
    <article aria-label={label} className="flex flex-col overflow-hidden rounded-xl border border-border bg-surface">
      <header className="flex items-center justify-between gap-2 bg-primary/10 px-4 py-2">
        <h3 className="font-semibold">
          <span aria-hidden="true">{icon} </span>
          {label}
        </h3>
        {editable ? (
          <span className="flex gap-2">
            <Button variant="outline" disabled={busy} onClick={() => onPick(slot)} aria-label={`${entry ? 'Change' : 'Add'} ${label.toLowerCase()} on ${formatDay(date)}`}>
              {entry ? 'Change' : 'Add'}
            </Button>
            {entry ? (
              <Button variant="outline" disabled={busy} onClick={() => onRemove(slot)} aria-label={`Remove ${label.toLowerCase()} on ${formatDay(date)}`}>
                Remove
              </Button>
            ) : null}
          </span>
        ) : null}
      </header>
      <div className="flex-1 space-y-3 p-4 text-sm">
        {recipe ? (
          <>
            <div>
              <Link to={`/recipes/${recipe.id}`} className="font-medium underline-offset-4 hover:underline">
                {recipe.name}
              </Link>
              {recipe.adaptedFrom ? <span className="text-xs font-medium"> (adapted for you)</span> : null}
              <p className="text-xs text-muted">
                {recipe.totalMinutes} min ·{' '}
                {recipe.kcalPerServing === null || recipe.kcalPerServing === undefined
                  ? 'energy not available'
                  : `${recipe.approximate ? '≈ ' : ''}${recipe.kcalPerServing.toLocaleString('en-GB', { maximumFractionDigits: 1 })} kcal`}
              </p>
            </div>
            <WhatToCook recipeId={recipe.id} />
          </>
        ) : entry ? (
          <p className="text-muted">This recipe is no longer available.</p>
        ) : (
          <p className="text-muted">Nothing planned</p>
        )}
      </div>
    </article>
  )
}

/** The ingredients and steps, read from the recipe itself (the same data as the recipe page, cached with it). */
function WhatToCook({ recipeId }: { recipeId: string }) {
  const recipe = useQuery({ queryKey: ['recipe', recipeId], queryFn: ({ signal }) => fetchRecipe(recipeId, signal) })
  if (recipe.isPending) return <p className="text-xs text-muted">Loading the recipe…</p>
  if (recipe.isError) return <p className="text-xs text-danger">We could not load the ingredients and steps.</p>
  return (
    <>
      <div>
        <h4 className="mb-1 font-medium">Ingredients</h4>
        <ul className="space-y-0.5">
          {recipe.data.ingredients.map((line) => (
            <li key={line.ingredientName} className="flex gap-2">
              <span aria-hidden="true" className="text-primary">
                ✓
              </span>
              <span>
                {line.ingredientName}, {line.quantityEstimated ? '≈ ' : ''}
                {line.quantityG.toLocaleString('en-GB', { maximumFractionDigits: 1 })} g
                {line.note ? <span className="text-xs text-muted"> ({line.note})</span> : null}
              </span>
            </li>
          ))}
        </ul>
      </div>
      {recipe.data.steps.length > 0 ? (
        <div>
          <h4 className="mb-1 font-medium">Preparation</h4>
          <ol className="list-decimal space-y-0.5 pl-5">
            {recipe.data.steps.map((step, index) => (
              <li key={index}>{step}</li>
            ))}
          </ol>
        </div>
      ) : null}
    </>
  )
}

function DayTotals({ day }: { day: PlanDay }) {
  if (!day.nutrition) return null
  const { total, approximate } = day.nutrition
  const tiles = [
    { label: 'Energy', value: number(total.kcal, 'kcal') },
    { label: 'Protein', value: number(total.proteinG, 'g') },
    { label: 'Carbohydrate', value: number(total.carbsG, 'g') },
    { label: 'Fat', value: number(total.fatG, 'g') },
  ]
  return (
    <section aria-label="Day total" className="space-y-2">
      <h3 className="text-sm font-medium">
        Day total, one serving of each{approximate ? ' (approximate)' : ''}
      </h3>
      <dl className="grid grid-cols-2 gap-3 sm:grid-cols-4">
        {tiles.map((tile) => (
          <div key={tile.label} className="rounded-xl border border-border bg-surface p-3">
            <dt className="text-xs text-muted">{tile.label}</dt>
            <dd className="font-semibold">{tile.value}</dd>
          </div>
        ))}
      </dl>
    </section>
  )
}
