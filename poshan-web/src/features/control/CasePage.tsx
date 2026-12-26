import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { useFormatsOf } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Checkbox, Facts, Loaded, TextLink } from '@/components/ui/parts'
import { ConfirmButton } from '@/components/work/ConfirmButton'
import { Failure } from '@/components/work/Failure'
import { StaffShell } from '@/components/work/StaffShell'
import { useAction } from '@/components/work/useAction'
import { STAFF_MEAL_STATUS } from '@/components/work/words'
import { portions, weekdayAndDate } from '@/components/words/format'
import { ALLERGEN } from '@/components/words/words'
import {
  type Case,
  type CaseDetail,
  casePhoto,
  casesKey,
  type CaseStep,
  closeCase,
  decideCase,
  fetchCase,
  fetchCaseKitchens,
  reassignCase,
} from './api'
import { CASE_KIND, text } from './text'

const words = text.cases
const ANY = 'any'
const KITCHEN_KINDS: Case['kind'][] = ['NO_KITCHEN', 'KITCHEN_PROBLEM', 'KITCHEN_NOT_ALLOWED']

/** One case: what happened, whom it concerns, and what can be done about it. */
export function CasePage() {
  const { caseId = '' } = useParams()
  return (
    <StaffShell needs="OPERATIONS">
      <TextLink to="/staff/cases" className="text-sm">
        {words.back}
      </TextLink>
      <Detail key={caseId} caseId={caseId} />
    </StaffShell>
  )
}

function Detail({ caseId }: { caseId: string }) {
  const formats = useFormatsOf()
  const detail = useQuery({
    queryKey: [...casesKey, caseId],
    queryFn: ({ signal }) => fetchCase(caseId, signal),
  })
  return (
    <Loaded query={detail}>
      {(data) => {
        const { summary, photoPresent } = data
        return (
          <>
            <h1 className="text-2xl font-semibold">{CASE_KIND[summary.kind]}</h1>
            <section className={`${card} space-y-3`}>
              <Facts
                rows={[
                  [words.cause, summary.cause],
                  [words.until, `${formats(summary.market).moment(summary.deadline)} (${words.left(summary.minutesLeft)})`],
                  [words.owner, summary.owner ?? words.nobody],
                ]}
              />
              {photoPresent ? (
                <a className="text-sm text-primary underline underline-offset-4" href={casePhoto(caseId)} download>
                  {text.photo}
                </a>
              ) : null}
            </section>
            <Meals meals={data.meals} />
            <Decisions detail={data} />
            <Close summary={summary} />
          </>
        )
      }}
    </Loaded>
  )
}

const Meals = ({ meals }: { meals: CaseDetail['meals'] }) => (
  <section className={`${card} space-y-2`}>
    <h2 className="text-lg font-semibold">{words.affected}</h2>
    <ul className="divide-y divide-border text-sm">
      {meals.map((meal) => (
        <li key={meal.customerMealId} className="flex flex-wrap justify-between gap-x-4 py-2">
          <span>
            {meal.name}
            <span className="block text-muted">{`${meal.customer}, ${weekdayAndDate(meal.serviceDate)}`}</span>
            {meal.conflict ? <span className="block text-danger">{meal.conflict}</span> : null}
          </span>
          <span>
            {STAFF_MEAL_STATUS[meal.status]}
            {meal.settled ? <span className="text-muted">{`, ${words.settled}`}</span> : null}
          </span>
        </li>
      ))}
    </ul>
  </section>
)

function Decisions({ detail: { summary, suggestion } }: { detail: CaseDetail }) {
  const decide = useAction((step: CaseStep) => decideCase(summary.id, step), [casesKey])
  const isKitchen = KITCHEN_KINDS.includes(summary.kind)
  const isOpen = summary.unsettledMeals > 0
  return (
    <>
      {isOpen && suggestion ? (
        <section className={`${card} space-y-3 text-sm`}>
          <h2 className="text-lg font-semibold">{words.substitute}</h2>
          <p className="font-medium">{words.replace(suggestion.replaced, suggestion.substitute)}</p>
          {suggestion.addedAllergens.length > 0 ? (
            <p className="font-medium text-danger">
              {words.added(suggestion.addedAllergens.map((allergen) => ALLERGEN[allergen]).join(', '))}
            </p>
          ) : null}
          <p className="text-muted">{words.conflicts}</p>
          <Button disabled={decide.isPending} onClick={() => decide.mutate('substitute-approval')}>
            {words.approve}
          </Button>
        </section>
      ) : null}
      {isOpen && isKitchen ? <OtherKitchen summary={summary} /> : null}
      <div className="flex flex-wrap gap-2">
        {summary.owner ? null : (
          <Button disabled={decide.isPending} onClick={() => decide.mutate('take')}>
            {words.take}
          </Button>
        )}
        {isOpen && isKitchen && summary.kind !== 'NO_KITCHEN' ? (
          <Button variant="outline" disabled={decide.isPending} onClick={() => decide.mutate('go-on')}>
            {words.goOn}
          </Button>
        ) : null}
        {isOpen ? (
          <ConfirmButton
            label={words.giveUp}
            confirm={words.giveUpConfirm(summary.unsettledMeals)}
            disabled={decide.isPending}
            onConfirm={() => decide.mutate('give-up')}
          />
        ) : null}
      </div>
      {isKitchen ? null : (
        <TextLink to={`/staff/runs?area=${summary.areaId}&week=${summary.week}`} className="text-sm">
          {words.toRuns}
        </TextLink>
      )}
      <Failure of={decide} />
    </>
  )
}

function OtherKitchen({ summary }: { summary: Case }) {
  const [chosen, setChosen] = useState('')
  const [reason, setReason] = useState('')
  const kitchens = useQuery({
    queryKey: [...casesKey, summary.id, 'kitchens'],
    queryFn: ({ signal }) => fetchCaseKitchens(summary.id, signal),
  })
  const move = useAction(
    () => reassignCase(summary.id, { kitchenId: chosen === ANY ? null : chosen, reason: reason.trim() }),
    [casesKey],
    () => setChosen(''),
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    move.mutate()
  }

  return (
    <form onSubmit={submit} className={`${card} space-y-3 text-sm`}>
      <h2 className="text-lg font-semibold">{words.otherKitchen}</h2>
      <Loaded query={kitchens}>
        {(options) => (
          <div>
            {summary.kind === 'NO_KITCHEN' ? null : (
              <Checkbox
                type="radio"
                name="kitchen"
                label={words.anyKitchen}
                checked={chosen === ANY}
                onChange={() => setChosen(ANY)}
              />
            )}
            {options.map(({ kitchenId, name, freePortions, brokenRules }) => (
              <Checkbox
                key={kitchenId}
                type="radio"
                name="kitchen"
                disabled={brokenRules.length > 0}
                checked={chosen === kitchenId}
                onChange={() => setChosen(kitchenId)}
                label={
                  <>
                    {name}{' '}
                    <span className="text-muted">{`(${brokenRules.join('; ') || words.free(portions(freePortions))})`}</span>
                  </>
                }
              />
            ))}
          </div>
        )}
      </Loaded>
      <Field
        id="move-reason"
        label={text.reason}
        required
        maxLength={500}
        value={reason}
        onChange={(event) => setReason(event.target.value)}
      />
      <Button type="submit" disabled={move.isPending || chosen === '' || reason.trim() === ''}>
        {words.move}
      </Button>
      <Failure of={move} />
    </form>
  )
}

function Close({ summary }: { summary: Case }) {
  const navigate = useNavigate()
  const [outcome, setOutcome] = useState<string>(words.outcomes[0])
  const [reason, setReason] = useState('')
  const close = useAction(
    () => closeCase(summary.id, { outcome, reason: reason.trim() }),
    // The case itself is gone from the queue; only the queue is read again.
    [],
    () => void navigate('/staff/cases'),
  )
  if (summary.unsettledMeals > 0) {
    return <p className="text-sm text-muted">{words.closeHint}</p>
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    close.mutate()
  }

  return (
    <form onSubmit={submit} className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.close}</h2>
      <SelectField
        label={words.outcome}
        value={outcome}
        onChange={(event) => setOutcome(event.target.value)}
        options={words.outcomes.map((item) => [item, item] as const)}
      />
      <Field
        id="close-reason"
        label={text.reason}
        required
        maxLength={1000}
        value={reason}
        onChange={(event) => setReason(event.target.value)}
      />
      <Button type="submit" disabled={close.isPending || reason.trim() === ''}>
        {words.close}
      </Button>
      <Failure of={close} />
    </form>
  )
}
