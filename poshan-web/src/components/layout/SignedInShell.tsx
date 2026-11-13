import type { ReactNode } from 'react'
import { Link } from 'react-router'
import { AppShell } from '@/components/layout/AppShell'
import { SignOutButton, useSession } from '@/features/authentication'

/** The page frame for signed-in screens: who is signed in, a way out, and a way home. */
export function SignedInShell({ children }: { children: ReactNode }) {
  const state = useSession()
  if (state.status !== 'signed-in') {
    return null
  }
  const { session } = state
  const name = session.displayName ?? session.email ?? 'there'

  return (
    <AppShell
      account={
        <div className="flex items-center gap-3">
          <Link to="/" className="text-sm text-primary underline-offset-4 hover:underline">
            Home
          </Link>
          <div className="hidden text-right text-sm sm:block">
            <p className="font-medium">{name}</p>
            {session.email ? <p className="text-xs text-muted">{session.email}</p> : null}
          </div>
          <SignOutButton />
        </div>
      }
    >
      {children}
    </AppShell>
  )
}
