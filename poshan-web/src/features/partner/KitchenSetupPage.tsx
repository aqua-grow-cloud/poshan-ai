import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useParams } from 'react-router'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Checkbox, Loaded, Notice } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { OrganisationShell } from '@/components/work/OrganisationShell'
import { useAction } from '@/components/work/useAction'
import { date } from '@/components/words/format'
import { CATEGORY, DIET, keysOf, WEEKDAY } from '@/components/words/words'
import { fetchKitchens, kitchensKey } from '@/services/api/work'
import { fetchSetup, type KitchenSetup, saveSetup, setupKey } from './api'
import { text } from './text'

const words = text.setup

/** What a kitchen can cook, how much and when. Work is only ever offered within these limits. */
export function KitchenSetupPage() {
  const { kitchenId = '' } = useParams()
  return (
    <OrganisationShell type="KITCHEN" ownerOnly>
      {({ id }) => <Setup organisationId={id} kitchenId={kitchenId} />}
    </OrganisationShell>
  )
}

function Setup({ organisationId, kitchenId }: { organisationId: string; kitchenId: string }) {
  const kitchens = useQuery({
    queryKey: kitchensKey(organisationId),
    queryFn: ({ signal }) => fetchKitchens(organisationId, signal),
  })
  const setup = useQuery({ queryKey: setupKey(kitchenId), queryFn: ({ signal }) => fetchSetup(kitchenId, signal) })
  return (
    <>
      <h1 className="text-2xl font-semibold">
        {kitchens.data?.find((item) => item.id === kitchenId)?.name ?? text.kitchens.title}
      </h1>
      <Loaded query={setup}>{(data) => <SetupForm kitchenId={kitchenId} setup={data} />}</Loaded>
    </>
  )
}

/** Adds an item or takes it away, keeping the order of the word list. */
const toggled = <T, K extends string>(items: T[], keyOf: (item: T) => K, order: K[], added: T) => {
  const key = keyOf(added)
  const next = items.some((item) => keyOf(item) === key)
    ? items.filter((item) => keyOf(item) !== key)
    : [...items, added]
  return next.sort((a, b) => order.indexOf(keyOf(a)) - order.indexOf(keyOf(b)))
}

function SetupForm({ kitchenId, setup }: { kitchenId: string; setup: KitchenSetup }) {
  const [portions, setPortions] = useState(String(setup.dailyPortions))
  const [hours, setHours] = useState(setup.hours)
  const [categories, setCategories] = useState(setup.categories)
  const [diets, setDiets] = useState(setup.diets)
  const [cuisines, setCuisines] = useState(setup.cuisines.join(', '))
  const [days, setDays] = useState(setup.days)
  const save = useAction((body: Parameters<typeof saveSetup>[1]) => saveSetup(kitchenId, body), [setupKey(kitchenId)])
  const booked = Object.entries(setup.bookedPortions)

  function submit(event: FormEvent) {
    event.preventDefault()
    save.mutate({
      dailyPortions: Number(portions),
      hours,
      categories: categories.map(({ category, maxPortions }) => ({ category, maxPortions: maxPortions ?? null })),
      cuisines: [...new Set(cuisines.split(',').map((item) => item.trim()).filter(Boolean))],
      diets,
      days,
    })
  }

  return (
    <form onSubmit={submit} className="space-y-6">
      {booked.length > 0 ? (
        <section className={card}>
          <h2 className="text-lg font-semibold">{words.booked}</h2>
          <ul className="mt-2 text-sm">
            {booked.map(([day, count]) => (
              <li key={day}>{words.bookedOn(date(day), count)}</li>
            ))}
          </ul>
        </section>
      ) : null}
      <section className={`${card} space-y-4`}>
        <Field
          label={words.portions}
          type="number"
          min={0}
          max={100_000}
          required
          className="max-w-40"
          value={portions}
          onChange={(event) => setPortions(event.target.value)}
        />
        <fieldset>
          <legend className="text-sm font-medium">{words.categories}</legend>
          {keysOf(CATEGORY).map((category) => {
            const chosen = categories.find((item) => item.category === category)
            return (
              <div key={category} className="flex flex-wrap items-center gap-x-4">
                <div className="w-40">
                  <Checkbox
                    label={CATEGORY[category]}
                    checked={chosen !== undefined}
                    onChange={() =>
                      setCategories(
                        toggled(categories, (item) => item.category, keysOf(CATEGORY), { category, maxPortions: null }),
                      )
                    }
                  />
                </div>
                {chosen ? (
                  <input
                    type="number"
                    min={0}
                    aria-label={words.limit(CATEGORY[category])}
                    placeholder="max."
                    className="h-10 w-24 rounded-md border border-border bg-surface px-3 text-sm"
                    value={chosen.maxPortions ?? ''}
                    onChange={(event) =>
                      setCategories(
                        categories.map((item) =>
                          item.category === category
                            ? { category, maxPortions: event.target.value === '' ? null : Number(event.target.value) }
                            : item,
                        ),
                      )
                    }
                  />
                ) : null}
              </div>
            )
          })}
        </fieldset>
        <fieldset>
          <legend className="text-sm font-medium">{words.diets}</legend>
          {keysOf(DIET).map((diet) => (
            <Checkbox
              key={diet}
              label={DIET[diet]}
              checked={diets.includes(diet)}
              onChange={() => setDiets(toggled(diets, (item) => item, keysOf(DIET), diet))}
            />
          ))}
        </fieldset>
        <Field label={words.cuisines} value={cuisines} onChange={(event) => setCuisines(event.target.value)} />
      </section>
      <fieldset className={card}>
        <legend className="float-left mb-2 w-full text-lg font-semibold">{words.hours}</legend>
        <div className="clear-both">
          {keysOf(WEEKDAY).map((weekday) => {
            const day = hours.find((item) => item.weekday === weekday)
            const change = (part: 'opens' | 'closes', value: string) =>
              setHours(hours.map((item) => (item.weekday === weekday ? { ...item, [part]: value } : item)))
            return (
              <div key={weekday} className="flex flex-wrap items-center gap-x-4">
                <div className="w-40">
                  <Checkbox
                    label={WEEKDAY[weekday]}
                    checked={day !== undefined}
                    onChange={() =>
                      setHours(
                        toggled(hours, (item) => item.weekday, keysOf(WEEKDAY), {
                          weekday,
                          opens: '08:00',
                          closes: '17:00',
                        }),
                      )
                    }
                  />
                </div>
                {day
                  ? (['opens', 'closes'] as const).map((part) => (
                      <input
                        key={part}
                        type="time"
                        required
                        aria-label={words[part](WEEKDAY[weekday])}
                        className="h-10 rounded-md border border-border bg-surface px-3 text-sm"
                        value={day[part]}
                        onChange={(event) => change(part, event.target.value)}
                      />
                    ))
                  : null}
              </div>
            )
          })}
        </div>
      </fieldset>
      <SpecialDays days={days} onChange={setDays} />
      <Failure of={save} />
      {save.isSuccess ? <Notice>{text.saved}</Notice> : null}
      <Button type="submit" size="lg" disabled={save.isPending}>
        {text.save}
      </Button>
    </form>
  )
}

type Days = KitchenSetup['days']

function SpecialDays({ days, onChange }: { days: Days; onChange: (days: Days) => void }) {
  const [day, setDay] = useState('')
  const [portions, setPortions] = useState('0')
  return (
    <section className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.days}</h2>
      <p className="text-sm text-muted">{words.daysHint}</p>
      <ul className="space-y-2 text-sm">
        {days.map((item) => (
          <li key={item.day} className="flex items-center justify-between gap-3">
            <span>{words.bookedOn(date(item.day), item.portions)}</span>
            <Button
              variant="outline"
              aria-label={words.removeDay(date(item.day))}
              onClick={() => onChange(days.filter((other) => other.day !== item.day))}
            >
              ×
            </Button>
          </li>
        ))}
      </ul>
      <div className="flex flex-wrap items-end gap-3">
        <Field label={words.day} type="date" value={day} onChange={(event) => setDay(event.target.value)} />
        <Field
          label={words.dayPortions}
          type="number"
          min={0}
          className="w-32"
          value={portions}
          onChange={(event) => setPortions(event.target.value)}
        />
        <Button
          variant="outline"
          disabled={day === '' || portions === ''}
          onClick={() => {
            onChange(
              [...days.filter((item) => item.day !== day), { day, portions: Number(portions) }].sort((a, b) =>
                a.day.localeCompare(b.day),
              ),
            )
            setDay('')
          }}
        >
          {words.addDay}
        </Button>
      </div>
    </section>
  )
}
