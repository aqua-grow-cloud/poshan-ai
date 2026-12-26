import type { ReactNode } from 'react'
import { useSession } from '@/features/authentication'
import { text } from './text'
import { isOperator } from './workStart'
import { WorkShell } from './WorkShell'

const OVERVIEW = { to: '/staff', label: text.menu.overview, end: true }
const OPERATOR_MENU = [
  OVERVIEW,
  { to: '/staff/permissions', label: text.menu.permissions },
  { to: '/operator/catalogue', label: text.menu.catalogue },
]

export function StaffShell({ children }: { children: ReactNode }) {
  const state = useSession()
  const operator = state.status === 'signed-in' && isOperator(state.session)
  return <WorkShell menu={operator ? OPERATOR_MENU : [OVERVIEW]}>{children}</WorkShell>
}
