import type { ReactNode } from 'react'
import { useParams } from 'react-router'
import { MarketScope } from '@/components/market/MarketScope'
import { Loaded } from '@/components/ui/parts'
import { StatusMessage } from '@/components/ui/status-message'
import type { MyOrganisation } from '@/services/api/work'
import { useWork } from './useWork'
import { menuText } from './words'
import { WorkShell } from './WorkShell'

type OrganisationShellProps = {
  type?: MyOrganisation['type']
  ownerOnly?: boolean
  children: (organisation: MyOrganisation) => ReactNode
}

/** A page of the organisation in the address, with its menu. The server checks every request again. */
export function OrganisationShell({ type, ownerOnly = false, children }: OrganisationShellProps) {
  const { organisationId } = useParams()
  const work = useWork()
  const mine = work.data?.organisations.find((item) => item.id === organisationId)
  return (
    <WorkShell menu={mine ? menuOf(mine) : undefined}>
      <Loaded query={work}>
        {() => {
          if (!mine || (type && mine.type !== type)) {
            return <Refused title={menuText.notMine} hint={menuText.notMineHint} />
          }
          return ownerOnly && mine.role !== 'OWNER' ? (
            <Refused title={menuText.ownerOnly} hint={menuText.ownerOnlyHint} />
          ) : (
            <MarketScope code={mine.market}>{children(mine)}</MarketScope>
          )
        }}
      </Loaded>
    </WorkShell>
  )
}

export const Refused = ({ title, hint }: { title: string; hint: string }) => (
  <StatusMessage title={title} tone="danger" role="alert">
    {hint}
  </StatusMessage>
)

function menuOf({ id, type, role, mayAcceptWork }: MyOrganisation) {
  const base = `/work/${id}`
  const overview = { to: base, label: menuText.overview, end: true }
  const daily =
    type === 'KITCHEN'
      ? [
          { to: `${base}/proposals`, label: menuText.proposals },
          { to: `${base}/cooking`, label: menuText.cook },
          { to: `${base}/shopping`, label: menuText.shopping },
          { to: `${base}/packing`, label: menuText.packing },
          { to: `${base}/handover`, label: menuText.handover },
        ]
      : type === 'DELIVERY'
        ? [
            ...(mayAcceptWork ? [{ to: `${base}/offers`, label: menuText.offers }] : []),
            { to: `${base}/runs`, label: menuText.runs },
          ]
        : []
  if (role !== 'OWNER') {
    return [overview, ...daily]
  }
  return [
    overview,
    ...daily,
    ...(type === 'KITCHEN' ? [{ to: `${base}/kitchens`, label: menuText.kitchens }] : []),
    ...(type === 'DELIVERY' ? [{ to: `${base}/times`, label: menuText.times }] : []),
    { to: `${base}/pay`, label: menuText.myPay },
    { to: `${base}/team`, label: menuText.team },
    { to: `${base}/approval`, label: menuText.approval },
  ]
}
