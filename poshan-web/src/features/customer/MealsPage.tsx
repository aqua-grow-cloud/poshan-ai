import { keepPreviousData, useQuery } from '@tanstack/react-query'
import { useDeferredValue, useState } from 'react'
import { DietMark } from '@/components/market/DietMark'
import { useAllergens } from '@/components/market/food'
import { useFormatsOf } from '@/components/market/useFormats'
import { fetchMeals, type MealFilters } from './api'
import { CountryChoice } from './CountryChoice'
import { CustomerShell } from './CustomerShell'
import { DiscoverTabs } from './DiscoverTabs'
import { amount } from '@/components/words/format'
import { card, input, Loaded, TextLink } from '@/components/ui/parts'
import { text } from './text'
import { useCountry } from './useCountry'
import { CATEGORY, DIET, keysOf, listed } from '@/components/words/words'

const NO_FILTERS: MealFilters = { text: '', category: '', diet: '', without: [], maxKcal: '' }

export function CustomerMealsPage() {
  const formats = useFormatsOf()
  const { country } = useCountry()
  const [filters, setFilters] = useState(NO_FILTERS)
  const asked = useDeferredValue(filters)
  const meals = useQuery({
    queryKey: ['meals', country.code, asked],
    queryFn: ({ signal }) => fetchMeals(country.code, asked, signal),
    placeholderData: keepPreviousData,
  })
  const allergenNames = useAllergens(country.code)
  const change = (part: Partial<MealFilters>) => setFilters((current) => ({ ...current, ...part }))

  return (
    <CustomerShell>
      <div className="space-y-6">
        <h1 className="text-2xl font-semibold">{text.discover.title}</h1>
        <CountryChoice />
        <DiscoverTabs />
        <form role="search" onSubmit={(event) => event.preventDefault()} className="space-y-3">
          <div className="grid gap-3 sm:grid-cols-4">
            <Labelled label={text.filters.text}>
              <input className={`${input} w-full`} value={filters.text} onChange={(e) => change({ text: e.target.value })} />
            </Labelled>
            <Labelled label={text.filters.category}>
              <Choice words={CATEGORY} value={filters.category} onChange={(category) => change({ category })} />
            </Labelled>
            <Labelled label={text.filters.diet}>
              <Choice words={DIET} value={filters.diet} onChange={(diet) => change({ diet })} />
            </Labelled>
            <Labelled label={text.filters.maxKcal}>
              <input
                className={`${input} w-full`}
                inputMode="numeric"
                value={filters.maxKcal}
                onChange={(e) => change({ maxKcal: e.target.value.replace(/\D/g, '').slice(0, 5) })}
              />
            </Labelled>
          </div>
          <details className={card}>
            <summary className="cursor-pointer text-sm font-medium">{text.filters.without}</summary>
            <div className="mt-3 grid grid-cols-2 gap-x-4 sm:grid-cols-4">
              {keysOf(allergenNames).map((allergen) => (
                <label key={allergen} className="flex min-h-10 items-center gap-2 text-sm">
                  <input
                    type="checkbox"
                    checked={filters.without.includes(allergen)}
                    onChange={(e) =>
                      change({
                        without: e.target.checked
                          ? [...filters.without, allergen]
                          : filters.without.filter((other) => other !== allergen),
                      })
                    }
                  />
                  {allergenNames[allergen]}
                </label>
              ))}
            </div>
            <p className="mt-2 text-xs text-muted">{text.meal.traces}</p>
          </details>
        </form>
        <Loaded query={meals}>
          {({ meals: found, removedMost }) =>
            found.length === 0 ? (
              <p role="status" className={`${card} text-sm text-muted`}>
                {text.filters.none(removedMost ? text.filters.names[removedMost] : undefined)}
              </p>
            ) : (
              <ul className="grid gap-4 sm:grid-cols-2 lg:grid-cols-3">
                {found.map((meal) => (
                  <li key={meal.mealId} className={`${card} space-y-1 text-sm`}>
                    <p className="text-xs text-muted">{CATEGORY[meal.category]}</p>
                    <p className="flex justify-between gap-4 text-base font-medium">
                      <span className="flex items-start gap-2">
                        <DietMark diets={meal.diets} market={meal.market} className="mt-1 size-4" />
                        <TextLink to={`/discover/meals/${meal.mealId}`}>{meal.name}</TextLink>
                      </span>
                      <span>{formats(meal.market).money(meal.priceCents)}</span>
                    </p>
                    <p>
                      {meal.allergens.length > 0 ? text.meal.contains(listed(allergenNames, meal.allergens)) : text.meal.noneShort}
                    </p>
                    <p className="text-muted">
                      {[listed(DIET, meal.diets), amount(meal.nutrition?.kcal, 'kcal')].filter(Boolean).join(' · ')}
                    </p>
                  </li>
                ))}
              </ul>
            )
          }
        </Loaded>
      </div>
    </CustomerShell>
  )
}

function Labelled({ label, children }: { label: string; children: React.ReactNode }) {
  return (
    <label className="block space-y-1 text-sm font-medium">
      <span>{label}</span>
      {children}
    </label>
  )
}

function Choice<K extends string>({
  words,
  value,
  onChange,
}: {
  words: Record<K, string>
  value: K | ''
  onChange: (value: K | '') => void
}) {
  return (
    <select className={`${input} w-full`} value={value} onChange={(event) => onChange(event.target.value as K | '')}>
      <option value="">{text.filters.any}</option>
      {keysOf(words).map((key) => (
        <option key={key} value={key}>
          {words[key]}
        </option>
      ))}
    </select>
  )
}
