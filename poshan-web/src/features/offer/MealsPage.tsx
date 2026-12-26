import { useQuery } from '@tanstack/react-query'
import { type FormEvent, type ReactNode, useState } from 'react'
import { useFormats, useMarkets } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Checkbox, Loaded } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { MarketField } from '@/components/work/MarketField'
import { StaffShell } from '@/components/work/StaffShell'
import { useAction } from '@/components/work/useAction'
import { CATEGORY, keysOf } from '@/components/words/words'
import { commonText } from '@/components/words/commonText'
import {
  activateMeal,
  changeMeal,
  createMeal,
  fetchMeals,
  type KitchenChoice,
  mealsKey,
  type MealValues,
  type OfferedMeal,
  type SellableRecipe,
} from './api'
import type { Market } from '@/services/api/markets'
import { cents } from '@/components/words/cents'
import { text } from './text'

const words = text.meals
/** The server names this first for every meal that is not on sale; the card says it already. */
const NOT_ACTIVE = 'It is not active'

/** Recipes become meals here, and only the platform sets their price. */
export function MealsPage() {
  return (
    <StaffShell needs="OPERATIONS">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <Meals />
    </StaffShell>
  )
}

function Meals() {
  const meals = useQuery({ queryKey: mealsKey, queryFn: ({ signal }) => fetchMeals(signal) })
  const markets = useMarkets()
  return (
    <Loaded query={meals}>
      {({ meals: items, recipes, kitchens }) => (
        <>
          <NewMeal recipes={recipes} kitchens={kitchens} markets={markets} />
          {items.length === 0 ? <p className="text-sm">{words.none}</p> : null}
          {items.map((item) => (
            <MealCard
              key={item.mealId}
              meal={item}
              kitchens={kitchens.filter(({ market }) => market === item.market)}
              market={markets.find(({ code }) => code === item.market)}
            />
          ))}
        </>
      )}
    </Loaded>
  )
}

type MealCardProps = { meal: OfferedMeal; kitchens: KitchenChoice[]; market: Market | undefined }

function MealCard({ meal, kitchens, market }: MealCardProps) {
  const { money } = useFormats(meal.market)
  const [changing, setChanging] = useState(false)
  const change = useAction((body: MealValues) => changeMeal(meal.mealId, body), [mealsKey], () => setChanging(false))
  const activate = useAction((active: boolean) => activateMeal(meal.mealId, active), [mealsKey])
  const name = meal.name || words.withoutRecipe
  const problems = meal.problems.filter((problem) => problem !== NOT_ACTIVE)
  return (
    <div role="group" aria-label={name} className={`${card} space-y-3`}>
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="font-semibold">{name}</h2>
          <p className="text-sm text-muted">
            {[
              market?.name ?? meal.market,
              CATEGORY[meal.category],
              money(meal.priceCents),
              meal.active ? words.onSale : words.offSale,
            ].join(' · ')}
          </p>
        </div>
        <div className="flex gap-2">
          {changing ? null : (
            <Button variant="outline" onClick={() => setChanging(true)}>
              {words.change}
            </Button>
          )}
          {meal.active ? (
            <Button variant="outline" disabled={activate.isPending} onClick={() => activate.mutate(false)}>
              {words.stop}
            </Button>
          ) : (
            <Button disabled={activate.isPending} onClick={() => activate.mutate(true)}>
              {words.sell}
            </Button>
          )}
        </div>
      </div>
      {problems.length > 0 ? (
        <ul className="list-disc pl-5 text-sm text-danger">
          {problems.map((problem) => (
            <li key={problem}>{problem}</li>
          ))}
        </ul>
      ) : null}
      <Failure of={activate} />
      {changing ? (
        <MealForm
          prefix={meal.mealId}
          initial={meal}
          market={market}
          kitchens={kitchens}
          pending={change.isPending}
          submitLabel={words.save}
          onCancel={() => setChanging(false)}
          onSubmit={(values) => change.mutate(values)}
        >
          <p className="text-xs text-muted">{words.priceHint}</p>
          <Failure of={change} />
        </MealForm>
      ) : null}
    </div>
  )
}

type NewMealProps = { recipes: SellableRecipe[]; kitchens: KitchenChoice[]; markets: Market[] }

function NewMeal({ recipes, kitchens, markets: known }: NewMealProps) {
  const [code, setCode] = useState('')
  const [recipeId, setRecipeId] = useState('')
  const recipe = recipes.find((item) => item.recipeId === recipeId)
  const possible = recipe ? known.filter((item) => recipe.markets.includes(item.code)) : known
  const market = possible.find((item) => item.code === code)
  const create = useAction(createMeal, [mealsKey], () => {
    setRecipeId('')
    setCode('')
  })
  return (
    <section aria-label={words.create} className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.create}</h2>
      {recipes.length === 0 ? (
        <p className="text-sm text-muted">{words.noRecipes}</p>
      ) : (
        <>
          <SelectField
            label={words.recipe}
            value={recipeId}
            onChange={(event) => setRecipeId(event.target.value)}
            options={[['', words.choose], ...recipes.map((item) => [item.recipeId, item.name] as const)]}
          />
          <MarketField markets={possible} value={market?.code ?? ''} onChange={setCode} />
          <MealForm
          key={`${recipeId}-${market?.code}`}
          prefix="new"
          initial={recipe ? { category: recipe.category, portionG: recipe.servingSizeG } : {}}
          market={market}
          kitchens={kitchens.filter((item) => item.market === market?.code)}
          pending={create.isPending || !recipe || !market}
          submitLabel={words.submit}
          onSubmit={(meal) => (market ? create.mutate({ recipeId, market: market.code, meal }) : undefined)}
        >
          <Failure of={create} />
        </MealForm>
        </>
      )}
    </section>
  )
}

type MealFormProps = {
  prefix: string
  initial: Partial<MealValues>
  market: Market | undefined
  kitchens: KitchenChoice[]
  pending: boolean
  submitLabel: string
  children?: ReactNode
  onCancel?: () => void
  onSubmit: (values: MealValues) => void
}

function MealForm({ prefix, initial, market, kitchens, pending, submitLabel, children, onCancel, onSubmit }: MealFormProps) {
  const [category, setCategory] = useState(initial.category ?? 'LUNCH')
  const [values, setValues] = useState({
    portion: String(initial.portionG ?? ''),
    price: initial.priceCents === undefined ? '' : String(initial.priceCents / 100),
    tax: String(initial.taxPercent ?? market?.taxRates[0] ?? ''),
    packaging: initial.packaging ?? '',
    useBy: String(initial.useByDays ?? 2),
  })
  // A rate from before the list stays visible; the server asks for a valid one.
  const rates = [...new Set([...(initial.taxPercent === undefined ? [] : [initial.taxPercent]), ...(market?.taxRates ?? [])])]
  const [kitchenIds, setKitchenIds] = useState(initial.kitchenIds ?? [])
  const field = (key: keyof typeof values) => ({
    id: `${prefix}-${key}`,
    label: key === 'price' ? words.price(market?.currency ?? '') : key === 'tax' ? words.tax(market?.taxName ?? '') : words[key],
    required: true,
    value: values[key],
    onChange: (event: { target: { value: string } }) => setValues({ ...values, [key]: event.target.value }),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    onSubmit({
      category,
      portionG: Number(values.portion),
      packaging: values.packaging.trim(),
      useByDays: Number(values.useBy),
      priceCents: cents(values.price),
      taxPercent: Number(values.tax),
      kitchenIds,
    })
  }

  return (
    <form onSubmit={submit} className="space-y-3">
      <div className="grid gap-3 sm:grid-cols-3">
        <SelectField
          id={`${prefix}-category`}
          label={words.category}
          value={category}
          onChange={(event) => setCategory(keysOf(CATEGORY).find((key) => key === event.target.value) ?? category)}
          options={keysOf(CATEGORY).map((key) => [key, CATEGORY[key]])}
        />
        <Field {...field('price')} type="number" min={0} step="0.01" />
        <SelectField {...field('tax')} options={rates.map((rate) => [String(rate), `${rate} %`])} />
        <Field {...field('portion')} type="number" min={1} max={3000} />
        <Field {...field('useBy')} type="number" min={0} max={60} />
        <Field {...field('packaging')} maxLength={100} />
      </div>
      <fieldset>
        <legend className="text-sm font-medium">{words.kitchens}</legend>
        {kitchens.length === 0 ? <p className="text-sm text-muted">{words.noKitchens}</p> : null}
        <div className="grid sm:grid-cols-2">
          {kitchens.map(({ id, name }) => (
            <Checkbox
              key={id}
              label={name}
              checked={kitchenIds.includes(id)}
              onChange={(event) =>
                setKitchenIds(event.target.checked ? [...kitchenIds, id] : kitchenIds.filter((item) => item !== id))
              }
            />
          ))}
        </div>
      </fieldset>
      {children}
      <div className="flex gap-2">
        <Button type="submit" disabled={pending}>
          {submitLabel}
        </Button>
        {onCancel ? (
          <Button variant="outline" onClick={onCancel}>
            {commonText.cancel}
          </Button>
        ) : null}
      </div>
    </form>
  )
}
