import { Link } from 'react-router'
import { AppShell } from '@/components/layout/AppShell'
import { Button } from '@/components/ui/button'
import { StatusMessage } from '@/components/ui/status-message'

export function NotFoundPage() {
  return (
    <AppShell>
      <StatusMessage
        title="Page not found"
        action={
          <Button asChild variant="outline">
            <Link to="/">Go to your dashboard</Link>
          </Button>
        }
      >
        The page you asked for does not exist.
      </StatusMessage>
    </AppShell>
  )
}
