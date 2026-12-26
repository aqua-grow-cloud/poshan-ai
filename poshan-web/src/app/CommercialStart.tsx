import { Navigate } from 'react-router'
import { SessionGate, useSession } from '@/features/authentication'
import { HomePage } from '@/features/customer/HomePage'
import { DashboardPage } from '@/features/dashboard/DashboardPage'

/** The start page of the commercial service: the home page for visitors, their own start page for everybody else. */
export function CommercialStart() {
  return (
    <SessionGate signedOut={<HomePage />}>
      <OwnStart />
    </SessionGate>
  )
}

function OwnStart() {
  const state = useSession()
  const operator = state.status === 'signed-in' && state.session.roles.includes('PLATFORM_OPERATOR')
  return operator ? <DashboardPage /> : <Navigate to="/week" replace />
}
