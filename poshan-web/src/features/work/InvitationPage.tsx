import { useMutation, useQueryClient } from '@tanstack/react-query'
import { type ReactNode, useEffect, useState } from 'react'
import { useNavigate } from 'react-router'
import { AppShell } from '@/components/layout/AppShell'
import { LegalLinks } from '@/components/legal/LegalLinks'
import { Button } from '@/components/ui/button'
import { card, Notice, TextLink } from '@/components/ui/parts'
import { StatusMessage } from '@/components/ui/status-message'
import { workKey } from '@/components/work/useWork'
import { SessionGate, SignInButton, SignOutButton, useSession } from '@/features/authentication'
import { acceptInvitation } from './api'
import { pendingInvitation } from './pendingInvitation'
import { text } from './text'

const tokenInAddress = () => window.location.hash.slice(1)
/** The secret does not stay in the address bar or the history. */
const cleanAddress = () => window.history.replaceState(window.history.state, '', window.location.pathname)

/** Behind the link in an invitation mail. The secret is in the hash, which browsers never send to a server. */
export function InvitationPage() {
  return (
    <SessionGate signedOut={<SignInFirst />}>
      <Accept />
    </SessionGate>
  )
}

function Frame({ account, children }: { account: ReactNode; children: ReactNode }) {
  return (
    <AppShell account={account} footer={<LegalLinks />}>
      <section className={`${card} mx-auto max-w-lg space-y-4`}>
        <h1 className="text-2xl font-semibold">{text.invitation.title}</h1>
        {children}
      </section>
    </AppShell>
  )
}

function SignInFirst() {
  useEffect(() => {
    const token = tokenInAddress()
    if (token) {
      pendingInvitation.set(token)
      cleanAddress()
    }
  }, [])
  return (
    <Frame account={null}>
      <p className="text-sm">{text.invitation.signIn}</p>
      <SignInButton size="lg" />
      <p className="text-sm">
        <TextLink to="/sign-up">{text.invitation.create}</TextLink>
      </p>
      <p className="text-sm text-muted">{text.invitation.createHint}</p>
    </Frame>
  )
}

function Accept() {
  const state = useSession()
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const [token] = useState(() => tokenInAddress() || pendingInvitation.get())
  useEffect(() => {
    pendingInvitation.clear()
    cleanAddress()
  }, [])
  const accept = useMutation({
    mutationFn: () => acceptInvitation(token),
    onSuccess: async () => {
      // Forgotten, not only marked as old: the start page must not decide by the answer from before.
      queryClient.removeQueries({ queryKey: workKey })
      await navigate('/', { replace: true })
    },
  })

  if (state.status !== 'signed-in') {
    return null
  }
  if (!token) {
    return (
      <AppShell account={<SignOutButton />}>
        <StatusMessage title={text.invitation.missing} tone="danger" role="alert">
          {text.invitation.missingHint}
        </StatusMessage>
      </AppShell>
    )
  }
  return (
    <Frame account={<SignOutButton />}>
      <p className="text-sm">{text.invitation.signedInAs(state.session.email ?? '')}</p>
      <Button size="lg" disabled={accept.isPending} onClick={() => accept.mutate()}>
        {text.invitation.accept}
      </Button>
      {accept.isError ? (
        <Notice tone="danger">
          <p className="font-medium">{text.invitation.failed}</p>
          <p>{accept.error.message}</p>
          <p>{text.invitation.again}</p>
        </Notice>
      ) : null}
    </Frame>
  )
}
