import { Navigate } from 'react-router'
import { LoadingScreen, UnreachableScreen } from '@/components/layout/ConnectionStates'
import { useWork } from '@/components/work/useWork'
import { SessionGate, useSession } from '@/features/authentication'
import { chosenPlan } from '@/features/customer/chosenPlan'
import { HomePage } from '@/features/customer/HomePage'
import { pendingInvitation } from '@/features/work/pendingInvitation'
import { isStaff, workStart } from '@/features/work/workStart'

/** The start page of the commercial service: the home page for visitors, their own start page for everybody else. */
export function CommercialStart() {
  return (
    <SessionGate signedOut={<HomePage />}>
      <OwnStart />
    </SessionGate>
  )
}

/** Signing in always comes back here, so this is where everybody goes on with what they were doing. */
function OwnStart() {
  const state = useSession()
  const work = useWork()
  if (state.status !== 'signed-in') {
    return null
  }
  if (pendingInvitation.get()) {
    return <Navigate to="/organisation-invitation" replace />
  }
  if (work.data === undefined) {
    return work.isPending ? (
      <LoadingScreen>Opening Poshan AI.</LoadingScreen>
    ) : (
      <UnreachableScreen onRetry={() => void work.refetch()} />
    )
  }
  const start = workStart(state.session, work.data)
  const isOrdering = chosenPlan.get() !== null && !isStaff(state.session, work.data)
  if (start && !isOrdering) {
    return <Navigate to={start} replace />
  }
  return <Navigate to={isOrdering || !state.session.emailVerified ? '/start' : '/week'} replace />
}
