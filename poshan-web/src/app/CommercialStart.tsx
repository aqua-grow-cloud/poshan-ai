import { Navigate } from 'react-router'
import { SessionGate, useSession } from '@/features/authentication'
import { chosenPlan } from '@/features/customer/chosenPlan'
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
  if (state.status !== 'signed-in') {
    return null
  }
  if (state.session.roles.includes('PLATFORM_OPERATOR')) {
    return <DashboardPage />
  }
  // Signing in always comes back here, so this is where a new customer goes on.
  const unfinished = !state.session.emailVerified || chosenPlan.get() !== null
  return <Navigate to={unfinished ? '/start' : '/week'} replace />
}
