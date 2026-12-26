import type { ReactNode } from 'react'
import { useNavigate } from 'react-router'
import { Button } from '@/components/ui/button'
import { Notice } from '@/components/ui/parts'
import { OrganisationShell } from '@/components/work/OrganisationShell'
import type { MyOrganisation } from '@/services/api/work'
import { text } from './text'
import { useForgetProof, useSendProofs, useWaitingProofs } from './useProofs'

const words = text.proofs

/** A page of a delivery company. It also shows, and sends, what is still on this phone. */
export const DeliveryShell = ({ children }: { children: (organisation: MyOrganisation) => ReactNode }) => (
  <OrganisationShell type="DELIVERY">
    {(organisation) => (
      <>
        <WaitingProofs organisationId={organisation.id} />
        {children(organisation)}
      </>
    )}
  </OrganisationShell>
)

function WaitingProofs({ organisationId }: { organisationId: string }) {
  const navigate = useNavigate()
  const proofs = useWaitingProofs()
  const { send, isSending } = useSendProofs(organisationId)
  const forget = useForgetProof()
  const unsent = proofs.filter((proof) => proof.refused === undefined).length
  return (
    <>
      {unsent > 0 ? (
        <Notice>
          <p>{words.waiting(unsent)}</p>
          <Button variant="outline" disabled={isSending} onClick={send}>
            {words.send}
          </Button>
        </Notice>
      ) : null}
      {proofs.map((proof) =>
        proof.refused === undefined ? null : (
          <Notice key={proof.stopId} tone="danger">
            <p>{words.refused(proof.fields.boxCode ?? '', proof.refused)}</p>
            <Button
              variant="outline"
              onClick={() =>
                forget.mutate(proof.stopId, {
                  onSuccess: () =>
                    void navigate(`/work/${proof.organisationId}/runs/${proof.runId}/stops/${proof.stopId}`),
                })
              }
            >
              {words.again}
            </Button>
          </Notice>
        ),
      )}
    </>
  )
}
