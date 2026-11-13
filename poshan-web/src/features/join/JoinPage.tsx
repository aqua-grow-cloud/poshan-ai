import { useQuery } from '@tanstack/react-query'
import { useParams } from 'react-router'
import { AppShell } from '@/components/layout/AppShell'
import { Button } from '@/components/ui/button'
import { StatusMessage } from '@/components/ui/status-message'
import { previewJoinLink } from './api'
import { JoinForm } from './JoinForm'

const REFUSALS = {
  EXPIRED: ['This link has expired', 'Ask the person who sent it for a new link.'],
  USED: ['This link has already been used', 'Each link works once. Ask for a new one, or sign in if you already joined.'],
  REVOKED: ['This link was cancelled', 'Ask the person who sent it for a new link.'],
  UNKNOWN: ['This link is not valid', 'Check that you copied the whole link, or ask for a new one.'],
} as const

/** The public page behind a join link. It needs no sign-in: the link itself is the invitation. */
export function JoinPage() {
  const { token = '' } = useParams()
  const preview = useQuery({
    queryKey: ['join-preview', token],
    queryFn: ({ signal }) => previewJoinLink(token, signal),
    retry: false,
    staleTime: Infinity,
  })

  return (
    <AppShell>
      {preview.isPending ? (
        <StatusMessage title="Checking your link…">One moment.</StatusMessage>
      ) : preview.isError ? (
        <StatusMessage
          title="We could not check this link"
          tone="danger"
          role="alert"
          action={
            <Button variant="outline" onClick={() => void preview.refetch()}>
              Try again
            </Button>
          }
        >
          Check your connection and try again.
        </StatusMessage>
      ) : preview.data.status === 'VALID' && preview.data.familyName && preview.data.declarationVersion ? (
        <JoinForm
          token={token}
          familyName={preview.data.familyName}
          declarationVersion={preview.data.declarationVersion}
        />
      ) : (
        <StatusMessage title={REFUSALS[preview.data.status === 'VALID' ? 'UNKNOWN' : preview.data.status][0]}>
          {REFUSALS[preview.data.status === 'VALID' ? 'UNKNOWN' : preview.data.status][1]}
        </StatusMessage>
      )}
    </AppShell>
  )
}
