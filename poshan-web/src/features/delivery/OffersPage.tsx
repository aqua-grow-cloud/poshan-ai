import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { useFormats } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Facts, Loaded, Notice } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { useAction } from '@/components/work/useAction'
import { acceptOffer, deliveryKey, type Offer, offers, refuseOffer } from './api'
import { DeliveryShell } from './DeliveryShell'
import { DriverSelect } from './DriverSelect'
import { text } from './text'

const words = text.offers

/** Runs that the company may take. The first company that accepts gets the run. */
export function OffersPage() {
  return (
    <DeliveryShell>
      {(organisation) => (
        <>
          <h1 className="text-2xl font-semibold">{words.title}</h1>
          {organisation.mayAcceptWork ? <Offers organisationId={organisation.id} /> : <Notice>{words.notAllowed}</Notice>}
        </>
      )}
    </DeliveryShell>
  )
}

function Offers({ organisationId }: { organisationId: string }) {
  const list = useQuery(offers(organisationId))
  return (
    <Loaded query={list}>
      {(items) =>
        items.length === 0 ? (
          <p className="text-sm">{words.none}</p>
        ) : (
          items.map((offer) => <OneOffer key={offer.id} organisationId={organisationId} offer={offer} />)
        )
      }
    </Loaded>
  )
}

function OneOffer({ organisationId, offer }: { organisationId: string; offer: Offer }) {
  const { moment, money, time } = useFormats()
  const navigate = useNavigate()
  const [driverId, setDriverId] = useState('')
  const [reason, setReason] = useState('')
  const changes = [deliveryKey(organisationId)]
  const accept = useAction(
    () => acceptOffer(organisationId, offer.id, driverId || null),
    changes,
    () => void navigate(`/work/${organisationId}/runs`),
  )
  const refuse = useAction(() => refuseOffer(organisationId, offer.id, reason.trim() || null), changes)
  const isBusy = accept.isPending || refuse.isPending
  return (
    <div role="group" aria-label={offer.kitchen} className={`${card} space-y-4`}>
      <Facts
        rows={[
          [words.kitchen, `${offer.kitchen}, ${offer.kitchenAddress}`],
          [words.pickup, moment(offer.pickupAt)],
          [words.window, `${time(offer.windowFrom)} – ${time(offer.windowTo)}`],
          [words.postcodes, offer.postcodes.join(', ')],
          [words.boxes, offer.boxes],
          [
            words.pay,
            <strong key="pay">{words.payOf(money(offer.payTotalCents), money(offer.payPerBoxCents))}</strong>,
          ],
          [words.respondBy, moment(offer.respondBy)],
        ]}
      />
      <DriverSelect id={`${offer.id}-driver`} organisationId={organisationId} value={driverId} onChange={setDriverId} />
      <Button size="lg" disabled={isBusy} onClick={() => accept.mutate()}>
        {words.accept}
      </Button>
      <Failure of={accept} />
      <div className="flex flex-wrap items-end gap-2 border-t border-border pt-4">
        <div className="min-w-48 flex-1">
          <Field
            id={`${offer.id}-reason`}
            label={words.reason}
            maxLength={500}
            value={reason}
            onChange={(event) => setReason(event.target.value)}
          />
        </div>
        <Button variant="outline" disabled={isBusy} onClick={() => refuse.mutate()}>
          {words.refuse}
        </Button>
      </div>
      <Failure of={refuse} />
    </div>
  )
}
