import type { ReactNode } from 'react'
import { AppShell } from '@/components/layout/AppShell'
import { Button } from '@/components/ui/button'
import { StatusMessage } from '@/components/ui/status-message'
import { SignInPage } from './SignInPage'
import { useSession } from './useSession'

/**
 * Shows its children only to a signed-in user. This is a convenience for the user, not a security
 * control: the API rejects every unauthenticated request on its own.
 */
export function SessionGate({ children }: { children: ReactNode }) {
  const state = useSession()

  if (state.status === 'loading') {
    return (
      <AppShell>
        <StatusMessage title="Loading…">Checking whether you are signed in.</StatusMessage>
      </AppShell>
    )
  }

  if (state.status === 'error') {
    return (
      <AppShell>
        <StatusMessage
          title="We could not reach Poshan AI"
          tone="danger"
          role="alert"
          action={
            <Button variant="outline" onClick={state.retry}>
              Try again
            </Button>
          }
        >
          Check your connection and try again.
        </StatusMessage>
      </AppShell>
    )
  }

  if (state.status === 'signed-out') {
    return <SignInPage />
  }

  return <>{children}</>
}
