import { useMutation, useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useSearchParams } from 'react-router'
import { isPostcodeOf, postcodeHelp, postcodeKeys } from '@/components/market/address'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import type { Market } from '@/services/api/markets'
import { SignInButton, useSession } from '@/features/authentication'
import { askToBeTold, fetchCoverage, fetchPlans, type Plan } from './api'
import { CountryChoice } from './CountryChoice'
import { CustomerShell } from './CustomerShell'
import { DiscoverTabs } from './DiscoverTabs'
import { amount } from '@/components/words/format'
import { card, Facts, input, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { text } from './text'
import { useCountry } from './useCountry'
import { CATEGORY, DIET, listed } from '@/components/words/words'

/** Does the kitchen reach me, and which plans are there? Works without an account. */
export function DiscoverPage() {
  const { country } = useCountry()
  const [params, setParams] = useSearchParams()
  const postcode = params.get('postcode') ?? ''
  const coverage = useQuery({
    queryKey: ['coverage', country.code, postcode],
    queryFn: ({ signal }) => fetchCoverage(country.code, postcode, signal),
    enabled: postcode !== '',
    // Every question is counted as interest in that postcode, so do not ask again without a reason.
    staleTime: Number.POSITIVE_INFINITY,
  })
  const plans = useQuery({
    queryKey: ['plans', country.code, postcode],
    queryFn: ({ signal }) => fetchPlans(country.code, postcode, signal),
    enabled: postcode === '' || coverage.data?.covered === true,
  })

  return (
    <CustomerShell>
      <div className="space-y-6">
        <h1 className="text-2xl font-semibold">{text.discover.title}</h1>
        {/* A postcode of one country says nothing in another. */}
        <CountryChoice onChosen={() => setParams({})} />
        <DiscoverTabs />
        <PostcodeForm
          key={`${country.code} ${postcode}`}
          country={country}
          initial={postcode}
          onCheck={(checked) => setParams({ postcode: checked })}
        />
        {postcode === '' ? (
          <PlanList query={plans} />
        ) : (
          <Loaded query={coverage}>
            {({ covered }) =>
              covered ? (
                <>
                  <Notice>{text.discover.covered(postcode)}</Notice>
                  <PlanList query={plans} />
                </>
              ) : (
                <NotCovered market={country.code} postcode={postcode} />
              )
            }
          </Loaded>
        )}
      </div>
    </CustomerShell>
  )
}

type PostcodeFormProps = { country: Market; initial: string; onCheck: (postcode: string) => void }

function PostcodeForm({ country, initial, onCheck }: PostcodeFormProps) {
  const [value, setValue] = useState(initial)
  const [invalid, setInvalid] = useState(false)

  function submit(event: FormEvent) {
    event.preventDefault()
    const valid = isPostcodeOf(country, value)
    setInvalid(!valid)
    if (valid) {
      onCheck(value.trim())
    }
  }

  return (
    <form onSubmit={submit} className="space-y-1" noValidate>
      <label htmlFor="postcode" className="text-sm font-medium">
        {text.discover.postcode(country.postcodeName)}
      </label>
      <div className="flex gap-2">
        <input
          id="postcode"
          className={`${input} w-32`}
          inputMode={postcodeKeys(country)}
          autoComplete="postal-code"
          maxLength={10}
          value={value}
          onChange={(event) => setValue(event.target.value)}
          aria-invalid={invalid || undefined}
          aria-describedby={invalid ? 'postcode-error' : undefined}
        />
        <Button type="submit" className="h-11">
          {text.discover.check}
        </Button>
      </div>
      {invalid ? (
        <p id="postcode-error" role="alert" className="text-sm text-danger">
          {postcodeHelp(country)}
        </p>
      ) : null}
    </form>
  )
}

function NotCovered({ market, postcode }: { market: string; postcode: string }) {
  const signedIn = useSession().status === 'signed-in'
  const ask = useMutation({ mutationFn: () => askToBeTold(market, postcode) })

  return (
    <div className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{text.discover.notCovered(postcode)}</h2>
      {ask.isSuccess ? (
        <Notice>{text.discover.willTell(postcode)}</Notice>
      ) : signedIn ? (
        <Button onClick={() => ask.mutate()} disabled={ask.isPending}>
          {text.discover.tellMe}
        </Button>
      ) : (
        <>
          <p className="text-sm text-muted">{text.discover.signInToBeTold}</p>
          <SignInButton />
        </>
      )}
      {ask.isError ? <Notice tone="danger">{ask.error.message}</Notice> : null}
    </div>
  )
}

function PlanList({ query }: { query: ReturnType<typeof useQuery<Plan[]>> }) {
  return (
    <Loaded query={query}>
      {(plans) =>
        plans.length === 0 ? (
          <p className={`${card} text-sm text-muted`}>{text.discover.noPlans}</p>
        ) : (
          <div className="grid gap-4 md:grid-cols-2">
            {plans.map((plan) => (
              <PlanCard key={plan.planId} plan={plan} />
            ))}
          </div>
        )
      }
    </Loaded>
  )
}

/** The same facts in the same order on every card, so that plans can be compared. */
function PlanCard({ plan }: { plan: Plan }) {
  const { money } = useFormats(plan.market)
  const meals = plan.slots.filter((slot) => slot.option === 0 && slot.week === 1).length
  const days = plan.dailyNutrition.filter((day) => day.week === 1).map((day) => day.total.kcal)
  const known = days.filter((kcal) => typeof kcal === 'number')
  // An average over days with unknown energy would look more certain than it is.
  const kcal = known.length > 0 && known.length === days.length ? known.reduce((sum, day) => sum + day, 0) / days.length : null

  return (
    <article aria-labelledby={`plan-${plan.planId}`} className={`${card} flex flex-col gap-4`}>
      <div className="space-y-1">
        <h2 id={`plan-${plan.planId}`} className="text-lg font-semibold">
          {plan.name}
        </h2>
        <p className="text-sm text-muted">{plan.description}</p>
      </div>
      <Facts
        rows={[
          [text.plan.wholeWeek, <strong key="price">{money(plan.weeklyPriceCents)}</strong>],
          [text.plan.perWeek, text.plan.meals(meals)],
          [text.plan.perMeal, meals === 0 ? '–' : money(Math.round(plan.weeklyPriceCents / meals))],
          [text.plan.perDay, amount(kcal, 'kcal')],
          [text.plan.categories, listed(CATEGORY, plan.categories)],
          [text.plan.diet, plan.diet ? DIET[plan.diet] : text.plan.anyDiet],
          [text.plan.by, `${plan.nutritionist.name}${plan.nutritionist.title ? `, ${plan.nutritionist.title}` : ''}`],
        ]}
      />
      <TextLink to={`/discover/plans/${plan.planId}`} className="mt-auto text-sm font-medium">
        {text.plan.see(plan.name)}
      </TextLink>
    </article>
  )
}
