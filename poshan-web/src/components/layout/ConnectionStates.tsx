import { AppShell } from '@/components/layout/AppShell'
import { Button } from '@/components/ui/button'
import { StatusMessage } from '@/components/ui/status-message'

export function LoadingScreen({ children }: { children: string }) {
  return (
    <AppShell>
      <StatusMessage title="Loading…">{children}</StatusMessage>
    </AppShell>
  )
}

export function UnreachableScreen({ onRetry }: { onRetry: () => void }) {
  return (
    <AppShell>
      <StatusMessage
        title="We could not reach Poshan AI"
        tone="danger"
        role="alert"
        action={
          <Button variant="outline" onClick={onRetry}>
            Try again
          </Button>
        }
      >
        Check your connection and try again.
      </StatusMessage>
    </AppShell>
  )
}
