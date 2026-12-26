import type { ReactNode } from 'react'
import { Loaded } from '@/components/ui/parts'
import { useSession } from '@/features/authentication'
import type { StaffPermission } from '@/services/api/work'
import { isOperator } from './access'
import { Refused } from './OrganisationShell'
import { useWork } from './useWork'
import { menuText } from './words'
import { WorkShell } from './WorkShell'

const ENTRIES: { to: string; label: string; needs: StaffPermission }[] = [
  { to: '/staff/figures', label: menuText.figures, needs: 'OPERATIONS' },
  { to: '/staff/cases', label: menuText.cases, needs: 'OPERATIONS' },
  { to: '/staff/cooking', label: menuText.cooking, needs: 'OPERATIONS' },
  { to: '/staff/runs', label: menuText.runs, needs: 'OPERATIONS' },
  { to: '/staff/support', label: menuText.support, needs: 'SUPPORT' },
  { to: '/staff/refunds', label: menuText.refunds, needs: 'FINANCE' },
  { to: '/staff/pay', label: menuText.pay, needs: 'FINANCE' },
  { to: '/staff/recall', label: menuText.recall, needs: 'RECALL' },
  { to: '/staff/partners', label: menuText.partners, needs: 'OPERATIONS' },
  { to: '/staff/meals', label: menuText.meals, needs: 'OPERATIONS' },
  { to: '/staff/content', label: menuText.content, needs: 'CONTENT_REVIEW' },
  { to: '/staff/rates', label: menuText.rates, needs: 'FINANCE' },
  { to: '/staff/areas', label: menuText.areas, needs: 'CONFIGURATION' },
  { to: '/staff/settings', label: menuText.settings, needs: 'CONFIGURATION' },
  { to: '/staff/audit', label: menuText.audit, needs: 'AUDIT' },
]

/** A page of the platform's staff. The menu shows what the person may do; the server checks every request again. */
export function StaffShell({ needs, children }: { needs?: StaffPermission; children: ReactNode }) {
  const state = useSession()
  const work = useWork()
  const operator = state.status === 'signed-in' && isOperator(state.session)
  const may = (permission: StaffPermission) => work.data?.permissions.includes(permission) ?? false
  const menu = [
    { to: '/staff', label: menuText.overview, end: true },
    ...ENTRIES.filter((entry) => may(entry.needs)),
    ...(operator
      ? [
          { to: '/staff/permissions', label: menuText.permissions },
          { to: '/operator/catalogue', label: menuText.catalogue },
        ]
      : []),
  ]
  return (
    <WorkShell menu={menu}>
      {needs ? (
        <Loaded query={work}>
          {() => (may(needs) ? children : <Refused title={menuText.noPermission} hint={menuText.noPermissionHint} />)}
        </Loaded>
      ) : (
        children
      )}
    </WorkShell>
  )
}
