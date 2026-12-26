import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useState } from 'react'
import { StatusMessage } from '@/components/ui/status-message'
import { SignInButton, sessionQueryKey, useSession } from '@/features/authentication'
import { confirmEmail } from './api'
import { CustomerShell } from './CustomerShell'
import { TextLink } from '@/components/ui/parts'
import { text } from './text'

/** Behind the link in the confirmation mail. The token is in the hash, which browsers never send to a server. */
export function VerifyEmailPage() {
  const queryClient = useQueryClient()
  const signedIn = useSession().status === 'signed-in'
  const [token] = useState(() => window.location.hash.slice(1))
  // A query, not a mutation, because it runs once per token however often the page is rendered.
  const confirmation = useQuery({
    queryKey: ['confirm-email', token],
    queryFn: async () => {
      await confirmEmail(token)
      await queryClient.invalidateQueries({ queryKey: sessionQueryKey })
      return true
    },
    enabled: token !== '',
    retry: false,
    staleTime: Number.POSITIVE_INFINITY,
    refetchOnWindowFocus: false,
    refetchOnReconnect: false,
  })
  // The token does not stay in the address bar or the history.
  useEffect(() => window.history.replaceState(window.history.state, '', window.location.pathname), [])

  const next = signedIn ? <TextLink to="/start">{text.verify.goOn}</TextLink> : <SignInButton size="lg" />
  return (
    <CustomerShell>
      {confirmation.isSuccess ? (
        <StatusMessage title={text.verify.done} action={next}>
          {signedIn ? text.verify.doneHint : text.verify.signInHint}
        </StatusMessage>
      ) : confirmation.isError || token === '' ? (
        <StatusMessage title={text.verify.failed} tone="danger" role="alert" action={next}>
          {confirmation.error?.message ?? text.verify.noToken} {text.verify.failedHint}
        </StatusMessage>
      ) : (
        <StatusMessage title={text.common.loading} />
      )}
    </CustomerShell>
  )
}
