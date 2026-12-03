import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Link } from 'react-router'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { Button } from '@/components/ui/button'
import { StatusMessage } from '@/components/ui/status-message'
import { ApiError } from '@/services/api/client'
import type { MealPlan, MealSlot } from '@/services/api/mealplan'
import { fetchAiStatus, fetchCandidates, fetchPlan, generatePlan, removeEntry, setEntry } from './api'
import { AdaptSection } from './AdaptSection'
import { DayView } from './DayView'
import { addDays, formatDay, todayInBerlin } from './dates'
import { SLOTS } from './slots'

type Target = { date: string; slot: MealSlot }

/** The person's week, built by hand: pick a recipe for a slot, change it, or take it out. */
export function PlanPage() {
  const queryClient = useQueryClient()
  const [week, setWeek] = useState<string | undefined>(undefined)
  const [target, setTarget] = useState<Target | null>(null)
  const [chosenDay, setChosenDay] = useState<string | undefined>(undefined)
  const plan = useQuery({ queryKey: ['plan', week ?? 'current'], queryFn: ({ signal }) => fetchPlan(week, signal), retry: false })
  const change = useMutation({
    mutationFn: (work: () => Promise<MealPlan>) => work(),
    // The server answers with the whole updated week, so the page shows that instead of asking again.
    onSuccess: (updated) => {
      setTarget(null)
      queryClient.setQueryData(['plan', week ?? 'current'], updated)
    },
  })

  const goToWeek = (next: string | undefined) => {
    setWeek(next)
    setChosenDay(undefined)
  }

  return (
    <SignedInShell>
      <div className="space-y-6">
        <h1 className="text-2xl font-semibold">Meal plan</h1>
        {plan.isPending ? (
          <StatusMessage title="Loading…">Getting your week.</StatusMessage>
        ) : plan.isError ? (
          plan.error instanceof ApiError && plan.error.status === 404 ? (
            <StatusMessage title="You are not in a family yet">Ask your family admin for a join link, then open it.</StatusMessage>
          ) : (
            <StatusMessage title="We could not load your plan" tone="danger" role="alert">
              {plan.error.message}
            </StatusMessage>
          )
        ) : (
          <>
            <nav aria-label="Week" className="flex flex-wrap items-center gap-3">
              <Button variant="outline" onClick={() => goToWeek(addDays(plan.data.weekStart, -7))}>
                ← Earlier
              </Button>
              <p className="text-sm font-medium">
                Week of {formatDay(plan.data.weekStart)} to {formatDay(addDays(plan.data.weekStart, 6))}
              </p>
              <Button variant="outline" onClick={() => goToWeek(addDays(plan.data.weekStart, 7))}>
                Later →
              </Button>
              {week ? (
                <Button variant="outline" onClick={() => goToWeek(undefined)}>
                  This week
                </Button>
              ) : null}
            </nav>
            {!plan.data.editable ? <p className="text-sm text-muted">This week is over, so it can only be looked at.</p> : null}
            {plan.data.editable ? <AiPanel plan={plan.data} onPlanned={(updated) => queryClient.setQueryData(['plan', week ?? 'current'], updated)} /> : null}
            {change.isError ? (
              <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
                {change.error.message}
              </p>
            ) : null}
            <DayStrip
              days={plan.data.days.map((day) => day.date)}
              selected={shownDay(plan.data.days.map((day) => day.date), chosenDay, week === undefined)}
              onSelect={setChosenDay}
            />
            {plan.data.days
              .filter((day) => day.date === shownDay(plan.data.days.map((d) => d.date), chosenDay, week === undefined))
              .map((day) => (
                <DayView
                  key={day.date}
                  day={day}
                  editable={plan.data.editable}
                  busy={change.isPending}
                  onPick={(slot) => setTarget({ date: day.date, slot })}
                  onRemove={(slot) => change.mutate(() => removeEntry(day.date, slot))}
                />
              ))}
            {target ? (
              <Picker
                target={target}
                onCancel={() => setTarget(null)}
                onChoose={(recipeId) => change.mutate(() => setEntry(target.date, target.slot, recipeId))}
                busy={change.isPending}
              />
            ) : null}
          </>
        )}
      </div>
    </SignedInShell>
  )
}

/** The day on show: the person's choice, else today when this is the current week, else the first day of the week. */
function shownDay(days: string[], chosen: string | undefined, currentWeek: boolean): string | undefined {
  if (chosen && days.includes(chosen)) return chosen
  const today = todayInBerlin()
  return currentWeek && days.includes(today) ? today : days[0]
}

function DayStrip({ days, selected, onSelect }: { days: string[]; selected: string | undefined; onSelect: (day: string) => void }) {
  return (
    <nav aria-label="Day" className="flex flex-wrap gap-2">
      {days.map((day) => (
        <Button key={day} variant={day === selected ? 'primary' : 'outline'} aria-current={day === selected ? 'date' : undefined} onClick={() => onSelect(day)}>
          {formatDay(day)}
        </Button>
      ))}
    </nav>
  )
}

function Picker({
  target,
  busy,
  onCancel,
  onChoose,
}: {
  target: Target
  busy: boolean
  onCancel: () => void
  onChoose: (recipeId: string) => void
}) {
  const [text, setText] = useState('')
  const candidates = useQuery({ queryKey: ['plan-candidates', target.slot], queryFn: ({ signal }) => fetchCandidates(target.slot, signal) })
  const shown = (candidates.data ?? []).filter((recipe) => recipe.name.toLowerCase().includes(text.trim().toLowerCase()))

  return (
    <section aria-label="Pick a recipe" className="space-y-3 rounded-xl border border-primary/40 bg-surface p-4">
      <div className="flex items-center justify-between gap-3">
        <h2 className="font-semibold">
          Pick a recipe for {SLOTS.find((item) => item.slot === target.slot)?.label.toLowerCase()} on {formatDay(target.date)}
        </h2>
        <Button variant="outline" onClick={onCancel}>
          Cancel
        </Button>
      </div>
      {candidates.isPending ? (
        <p className="text-sm text-muted">Loading recipes…</p>
      ) : candidates.isError ? (
        <p role="alert" className="text-sm text-danger">
          {candidates.error.message}
        </p>
      ) : candidates.data.length === 0 ? (
        <p className="text-sm text-muted">
          No recipe fits your food preferences yet. You can{' '}
          <Link to="/account/food" className="text-primary underline-offset-4 hover:underline">
            change your preferences
          </Link>
          .
        </p>
      ) : (
        <>
          <div className="space-y-1">
            <label htmlFor="pick-filter" className="text-xs text-muted">
              Filter by name
            </label>
            <input id="pick-filter" className="h-10 w-full rounded-md border border-border bg-surface px-3 text-sm" value={text} onChange={(e) => setText(e.target.value)} />
          </div>
          <ul className="divide-y divide-border rounded-xl border border-border">
            {shown.map((recipe) => (
              <li key={recipe.id}>
                <button type="button" disabled={busy} className="w-full p-3 text-left text-sm hover:bg-background" onClick={() => onChoose(recipe.id)}>
                  <span className="font-medium">{recipe.name}</span>
                  <span className="text-xs text-muted">
                    {' '}
                    · {recipe.kind === 'SNACK_OPTION' ? 'snack option · ' : ''}
                    {recipe.adaptedFrom ? `adapted for you from ${recipe.adaptedFrom}` : recipe.cuisine} · {recipe.totalMinutes} min
                  </span>
                </button>
              </li>
            ))}
          </ul>
        </>
      )}
      <AdaptSection />
    </section>
  )
}

const DEFAULT_AI_SLOTS: MealSlot[] = ['LUNCH', 'DINNER']

/**
 * Asks the AI to plan the week. It chooses only among published recipes that fit the person's preferences and
 * sees nothing about them; whatever it answers is checked before anything is saved.
 */
function AiPanel({ plan, onPlanned }: { plan: MealPlan; onPlanned: (plan: MealPlan) => void }) {
  const queryClient = useQueryClient()
  const status = useQuery({ queryKey: ['ai-status'], queryFn: ({ signal }) => fetchAiStatus(signal) })
  const [slots, setSlots] = useState<MealSlot[]>(DEFAULT_AI_SLOTS)
  const plan_ = useMutation({
    mutationFn: () => generatePlan(plan.weekStart, slots),
    onSuccess: (updated) => {
      onPlanned(updated)
      return queryClient.invalidateQueries({ queryKey: ['ai-status'] })
    },
    onError: () => queryClient.invalidateQueries({ queryKey: ['ai-status'] }),
  })

  const toggle = (slot: MealSlot) =>
    setSlots((current) => (current.includes(slot) ? current.filter((item) => item !== slot) : [...current, slot]))

  function start() {
    const replaces = plan.days.some((day) => day.entries.some((entry) => slots.includes(entry.slot)))
    if (replaces && !window.confirm('This replaces what is already planned for these meals. Continue?')) {
      return
    }
    plan_.mutate()
  }

  if (status.isPending || status.isError) {
    return null
  }
  const { available, remainingToday } = status.data
  return (
    <section aria-label="Plan with AI" className="space-y-3 rounded-xl border border-border bg-surface p-4">
      <h2 className="font-semibold">Plan with AI</h2>
      {!available ? (
        <p className="text-sm text-muted">AI planning is switched off. You can still plan by hand below.</p>
      ) : (
        <>
          <p className="text-sm text-muted">
            The AI picks from published recipes that fit your food preferences. It sees only recipe names, cuisines and times, nothing
            about you. Days that are over are left alone.
          </p>
          <fieldset className="flex flex-wrap gap-4">
            <legend className="sr-only">Meals to plan</legend>
            {SLOTS.map(({ slot, label }) => (
              <label key={slot} className="flex items-center gap-2 text-sm">
                <input type="checkbox" checked={slots.includes(slot)} onChange={() => toggle(slot)} />
                {label}
              </label>
            ))}
          </fieldset>
          <div className="flex flex-wrap items-center gap-3">
            <Button onClick={start} disabled={plan_.isPending || slots.length === 0 || remainingToday === 0}>
              {plan_.isPending ? 'Asking the AI…' : 'Plan this week with AI'}
            </Button>
            <p className="text-xs text-muted">
              {remainingToday === 0 ? "You have used all of today's AI plans." : `${remainingToday} AI plans left today.`}
            </p>
          </div>
        </>
      )}
      {plan_.isError ? (
        <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
          {plan_.error.message}
        </p>
      ) : null}
    </section>
  )
}
