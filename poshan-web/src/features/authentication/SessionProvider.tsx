import { useQuery } from '@tanstack/react-query'
import { type ReactNode, useMemo } from 'react'
import { fetchSession } from './api'
import { SessionContext, type SessionState } from './session-context'

const sessionQueryKey = ['session'] as const

/** Asks the API who is signed in. The answer is the single source of truth for the UI. */
export function SessionProvider({ children }: { children: ReactNode }) {
  const query = useQuery({
    queryKey: sessionQueryKey,
    queryFn: ({ signal }) => fetchSession(signal),
    staleTime: 60_000,
    retry: false,
  })

  const { status, data, refetch } = query
  const state = useMemo<SessionState>(() => {
    if (status === 'pending') {
      return { status: 'loading' }
    }
    if (status === 'error') {
      return { status: 'error', retry: () => void refetch() }
    }
    return data ? { status: 'signed-in', session: data } : { status: 'signed-out' }
  }, [status, data, refetch])

  return <SessionContext.Provider value={state}>{children}</SessionContext.Provider>
}
