import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useAllergens } from '@/components/market/food'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Facts, Loaded, Notice } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { KitchenShell } from '@/components/work/KitchenShell'
import { useAction } from '@/components/work/useAction'
import { weekdayAndDate } from '@/components/words/format'
import { CATEGORY, listed } from '@/components/words/words'
import { acceptWork, type Batch, fetchProposals, kitchenKey, refuseWork } from './api'
import { text } from './text'
import { weight } from './weight'

const words = text.proposals

/** What the platform asks the kitchen to cook. */
export function ProposalsPage() {
  return (
    <KitchenShell>
      {({ organisation, kitchen }) => (
        <>
          <h1 className="text-2xl font-semibold">{words.title}</h1>
          {organisation.mayAcceptWork ? null : <Notice>{words.notAllowed}</Notice>}
          <Proposals key={kitchen.id} kitchenId={kitchen.id} mayAnswer={organisation.mayAcceptWork} />
        </>
      )}
    </KitchenShell>
  )
}

function Proposals({ kitchenId, mayAnswer }: { kitchenId: string; mayAnswer: boolean }) {
  const proposals = useQuery({
    queryKey: [...kitchenKey(kitchenId), 'proposals'],
    queryFn: ({ signal }) => fetchProposals(kitchenId, signal),
  })
  return (
    <Loaded query={proposals}>
      {(items) =>
        items.length === 0 ? (
          <p className="text-sm">{words.none}</p>
        ) : (
          items.map((item) => <Proposal key={item.id} kitchenId={kitchenId} batch={item} mayAnswer={mayAnswer} />)
        )
      }
    </Loaded>
  )
}

function Proposal({ kitchenId, batch, mayAnswer }: { kitchenId: string; batch: Batch; mayAnswer: boolean }) {
  const allergenNames = useAllergens()
  const { moment, money } = useFormats()
  const { id, name, payCents, portions } = batch
  const [wanted, setWanted] = useState(String(portions))
  const [reason, setReason] = useState('')
  const changes = [kitchenKey(kitchenId)]
  const accept = useAction(() => acceptWork(kitchenId, id, Number(wanted)), changes)
  const refuse = useAction(() => refuseWork(kitchenId, id, reason.trim()), changes)
  const isBusy = accept.isPending || refuse.isPending
  const isPossible = Number.isInteger(Number(wanted)) && Number(wanted) >= 1 && Number(wanted) <= portions
  return (
    <div role="group" aria-label={name} className={`${card} space-y-4`}>
      <div>
        <h2 className="text-lg font-semibold">{name}</h2>
        <p className="text-sm text-muted">{CATEGORY[batch.category]}</p>
      </div>
      <Facts
        rows={[
          [words.answerBy, <strong key="by">{batch.respondBy ? moment(batch.respondBy) : ''}</strong>],
          [words.cook, weekdayAndDate(batch.productionDate)],
          [words.serve, weekdayAndDate(batch.serviceDate)],
          [words.count, portions],
          [words.pay, payCents == null ? words.noPay : money(payCents)],
          ...(payCents == null ? [] : ([[words.total, money(payCents * portions)]] as const)),
          [words.allergens, listed(allergenNames, batch.allergens) || words.noAllergens],
        ]}
      />
      <details className="text-sm">
        <summary className="cursor-pointer py-1 font-medium">{words.ingredients}</summary>
        <ul className="mt-1 space-y-1">
          {batch.needs.map((need) => (
            <li key={need.ingredientId}>{`${need.name}: ${weight(need.gramsWithWaste)}`}</li>
          ))}
        </ul>
      </details>
      {mayAnswer ? (
        <div className="grid gap-4 sm:grid-cols-2">
          <div className="space-y-2">
            <Field
              id={`${id}-portions`}
              label={words.wanted}
              type="number"
              min={1}
              max={portions}
              value={wanted}
              onChange={(event) => setWanted(event.target.value)}
            />
            <Button size="lg" disabled={isBusy || !isPossible} onClick={() => accept.mutate()}>
              {words.accept(Number(wanted))}
            </Button>
          </div>
          <div className="space-y-2">
            <Field
              id={`${id}-reason`}
              label={words.reason}
              maxLength={500}
              value={reason}
              onChange={(event) => setReason(event.target.value)}
            />
            <Button
              size="lg"
              variant="outline"
              disabled={isBusy || reason.trim() === ''}
              onClick={() => refuse.mutate()}
            >
              {words.refuse}
            </Button>
          </div>
        </div>
      ) : null}
      <Failure of={accept} />
      <Failure of={refuse} />
    </div>
  )
}
