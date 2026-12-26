import type { ReactNode } from 'react'
import { LoadingScreen, UnreachableScreen } from '@/components/layout/ConnectionStates'
import { SignInPage } from './SignInPage'
import { useSession } from './useSession'

type SessionGateProps = {
  children: ReactNode
  /** What a visitor without a session sees; the family pilot's sign-in page unless told otherwise. */
  signedOut?: ReactNode
}

/**
 * Shows its children only to a signed-in user. This is a convenience for the user, not a security
 * control: the API rejects every unauthenticated request on its own.
 */
export function SessionGate({ children, signedOut = <SignInPage /> }: SessionGateProps) {
  const state = useSession()

  if (state.status === 'loading') {
    return <LoadingScreen>Checking whether you are signed in.</LoadingScreen>
  }
  if (state.status === 'error') {
    return <UnreachableScreen onRetry={state.retry} />
  }
  return <>{state.status === 'signed-out' ? signedOut : children}</>
}
