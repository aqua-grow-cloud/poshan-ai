import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate, useParams } from 'react-router'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Checkbox, Facts, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { StaffShell } from '@/components/work/StaffShell'
import { useAction } from '@/components/work/useAction'
import { amount, date, NUTRIENTS } from '@/components/words/format'
import { ALLERGEN, CATEGORY, DIET, keysOf, listed, WEEKDAY } from '@/components/words/words'
import {
  type ContentKind,
  contentKey,
  contentKindSchema,
  fetchSheet,
  licencePath,
  review,
  type ReviewPlan,
  type ReviewRecipe,
  type ReviewSheet,
} from './api'
import { text } from './text'

const words = text.content

/** One item with everything a reviewer has to judge, and the decision below it. */
export function ReviewPage() {
  const { kind, id = '' } = useParams()
  const known = contentKindSchema.safeParse(kind)
  return (
    <StaffShell needs="CONTENT_REVIEW">
      <TextLink to="/staff/content" className="text-sm">
        {words.back}
      </TextLink>
      {known.success ? <Sheet kind={known.data} id={id} /> : null}
    </StaffShell>
  )
}

function Sheet({ kind, id }: { kind: ContentKind; id: string }) {
  const sheet = useQuery({ queryKey: [...contentKey, kind, id], queryFn: ({ signal }) => fetchSheet(kind, id, signal) })
  return (
    <Loaded query={sheet}>
      {(data) => (
        <>
          <div>
            <h1 className="text-2xl font-semibold">{data.title}</h1>
            <p className="text-sm text-muted">
              {[words.kind[kind], data.author.name, data.author.title].filter(Boolean).join(' · ')}
            </p>
          </div>
          {data.recipe ? <Recipe recipe={data.recipe} names={data.names} /> : null}
          {data.plan ? <Plan plan={data.plan} names={data.names} /> : null}
          {data.reference ? (
            <section className={`${card} space-y-2 text-sm`}>
              <p>{data.reference.description}</p>
              <Facts
                rows={[
                  [words.creator, data.reference.creator],
                  [words.link, <OutsideLink key="link" to={data.reference.link} />],
                ]}
              />
            </section>
          ) : null}
          <Decision sheet={data} />
        </>
      )}
    </Loaded>
  )
}

/** Shown in full, so that the reviewer sees where it leads. Only web addresses become a link. */
const OutsideLink = ({ to }: { to: string }) =>
  /^https?:\/\//i.test(to) ? (
    <a href={to} target="_blank" rel="noopener noreferrer" className="break-all text-primary underline underline-offset-4">
      {to}
    </a>
  ) : (
    <span className="break-all">{to}</span>
  )

function Warnings({ problems, claims }: { problems: string[]; claims: string[] }) {
  return (
    <>
      {problems.length > 0 ? (
        <Notice tone="danger">
          <p className="font-medium">{words.problems}</p>
          <ul className="list-disc pl-5">
            {problems.map((problem) => (
              <li key={problem}>{problem}</li>
            ))}
          </ul>
        </Notice>
      ) : null}
      {claims.length > 0 ? (
        <Notice tone="danger">
          <p>{`${words.claims}: ${claims.join(', ')}`}</p>
        </Notice>
      ) : null}
    </>
  )
}

/** Leaves out what the author did not fill in. */
const filled = (rows: (readonly [string, React.ReactNode])[]) =>
  rows.filter(([, value]) => value !== null && value !== undefined && value !== '')

const celsius = (value: number | null | undefined) => (value === null || value === undefined ? null : `${value} °C`)

function Recipe({ recipe, names }: { recipe: ReviewRecipe; names: Record<string, string> }) {
  const { content } = recipe
  const { source } = content
  return (
    <>
      <Warnings problems={recipe.problems} claims={recipe.claims} />
      <section className={`${card} space-y-3`}>
        <h2 className="text-lg font-semibold">{words.facts}</h2>
        <p className="text-sm">{content.description}</p>
        <Facts
          rows={[
            [words.category, CATEGORY[content.category]],
            [words.cuisine, content.cuisine],
            [words.time, words.minutes(content.prepMinutes, content.cookMinutes)],
            [words.servings, words.serving(content.servings, content.servingSizeG)],
            [words.forSale, content.forSale ? words.yes : words.no],
            [words.diets, listed(DIET, recipe.diets) || words.none],
            [words.allergens, <strong key="a">{listed(ALLERGEN, recipe.allergens) || words.none}</strong>],
          ]}
        />
      </section>
      <div className="grid gap-6 sm:grid-cols-2">
        <section className={`${card} space-y-2`}>
          <h2 className="text-lg font-semibold">{words.ingredients}</h2>
          <ul className="space-y-1 text-sm">
            {content.lines.map((line, index) => (
              <li key={index}>
                {`${line.quantity} ${line.unit.toLowerCase()} ${names[line.ingredientId] ?? line.ingredientId}`}
                {line.lossPercent > 0 || line.note ? (
                  <span className="text-muted">
                    {` (${[line.lossPercent > 0 ? words.loss(line.lossPercent) : null, line.note].filter(Boolean).join(', ')})`}
                  </span>
                ) : null}
              </li>
            ))}
          </ul>
        </section>
        <section className={`${card} space-y-2`}>
          <h2 className="text-lg font-semibold">{words.nutrition}</h2>
          <Facts
            rows={NUTRIENTS.map((row) => [row.label, amount(recipe.nutritionPerServing[row.key], row.unit, row.digits)])}
          />
          <p className="text-xs text-muted">{words.sources(recipe.nutritionSources.join(', '))}</p>
        </section>
      </div>
      <section className={`${card} space-y-2`}>
        <h2 className="text-lg font-semibold">{words.steps}</h2>
        <ol className="list-decimal space-y-1 pl-5 text-sm">
          {content.steps.map((step, index) => (
            <li key={index}>{step}</li>
          ))}
        </ol>
      </section>
      <div className="grid gap-6 sm:grid-cols-2">
        <section className={`${card} space-y-2`}>
          <h2 className="text-lg font-semibold">{words.safety}</h2>
          <Facts
            rows={filled([
              [words.storage, content.storage],
              [words.maxStorage, celsius(content.maxStorageCelsius)],
              [words.minCore, celsius(content.minCoreCelsius)],
              [words.shelfLife, content.shelfLifeDays ? words.days(content.shelfLifeDays) : null],
              [words.reheating, content.reheating],
            ])}
          />
        </section>
        <section className={`${card} space-y-2`}>
          <h2 className="text-lg font-semibold">{words.rights}</h2>
          <Facts
            rows={filled([
              [words.source, source.type.toLowerCase().replaceAll('_', ' ')],
              [words.author, source.author],
              [words.work, source.title],
              [words.link, source.link ? <OutsideLink to={source.link} /> : null],
              [words.licence, source.licence],
              [
                words.licenceUntil,
                source.licenceUnlimited ? words.unlimited : source.licenceUntil ? date(source.licenceUntil) : null,
              ],
              [words.commercial, source.commercialRights ? words.yes : words.no],
            ])}
          />
          {recipe.licenceFilePresent ? (
            <a href={licencePath(recipe.id)} download className="text-sm text-primary underline underline-offset-4">
              {words.openLicence}
            </a>
          ) : null}
        </section>
      </div>
    </>
  )
}

function Plan({ plan, names }: { plan: ReviewPlan; names: Record<string, string> }) {
  const { content } = plan
  const categories = keysOf(CATEGORY).filter((category) => content.categories.includes(category))
  return (
    <>
      <Warnings problems={plan.problems} claims={plan.claims} />
      <section className={`${card} space-y-2 text-sm`}>
        <p>{content.description}</p>
        <Facts rows={[[words.goal, content.goal]]} />
      </section>
      {Array.from({ length: content.weeks }, (_, index) => index + 1).map((week) => (
        <section key={week} className={`${card} overflow-x-auto`}>
          <h2 className="text-lg font-semibold">{words.week(week)}</h2>
          <table className="mt-2 w-full text-left text-sm">
            <thead>
              <tr>
                <th className="p-2 font-medium">{words.day}</th>
                {categories.map((category) => (
                  <th key={category} className="p-2 font-medium">
                    {CATEGORY[category]}
                  </th>
                ))}
              </tr>
            </thead>
            <tbody>
              {keysOf(WEEKDAY).map((weekday) => (
                <tr key={weekday} className="border-t border-border align-top">
                  <th scope="row" className="p-2 font-medium">
                    {WEEKDAY[weekday]}
                  </th>
                  {categories.map((category) => (
                    <td key={category} className="p-2">
                      {content.slots
                        .filter((slot) => slot.week === week && slot.weekday === weekday && slot.category === category)
                        .sort((a, b) => a.option - b.option)
                        .map((slot) => (
                          <span key={slot.option} className={slot.option > 0 ? 'block text-muted' : 'block'}>
                            {slot.option > 0 ? `${words.swap} ` : null}
                            {names[slot.mealId] ?? slot.mealId}
                          </span>
                        ))}
                    </td>
                  ))}
                </tr>
              ))}
            </tbody>
          </table>
        </section>
      ))}
    </>
  )
}

const UNCHECKED = { rights: false, allergens: false, nutrition: false, foodSafety: false, claims: false }

function Decision({ sheet: { kind, id } }: { sheet: ReviewSheet }) {
  const navigate = useNavigate()
  const [checklist, setChecklist] = useState(UNCHECKED)
  const [reason, setReason] = useState('')
  const send = useAction(
    (approve: boolean) => review(kind, id, { checklist, approve, reason: approve ? null : reason.trim() }),
    [contentKey],
    () => void navigate('/staff/content'),
  )
  return (
    <section className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.decision}</h2>
      {keysOf(words.checks).map((check) => (
        <Checkbox
          key={check}
          label={words.checks[check]}
          checked={checklist[check]}
          onChange={(event) => setChecklist({ ...checklist, [check]: event.target.checked })}
        />
      ))}
      <Button disabled={send.isPending || !Object.values(checklist).every(Boolean)} onClick={() => send.mutate(true)}>
        {words.approve}
      </Button>
      <Field label={words.reason} maxLength={2000} value={reason} onChange={(event) => setReason(event.target.value)} />
      <Button variant="outline" disabled={send.isPending || reason.trim() === ''} onClick={() => send.mutate(false)}>
        {words.sendBack}
      </Button>
      <Failure of={send} />
    </section>
  )
}
