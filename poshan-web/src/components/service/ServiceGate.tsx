import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { LoadingScreen, UnreachableScreen } from '@/components/layout/ConnectionStates'
import { fetchIsCommercial, versionQueryKey } from '@/services/api/version'

type ServiceGateProps = {
  /** Shown where the commercial service is switched on. */
  commercial: ReactNode
  /** Shown in the family pilot. */
  family: ReactNode
}

/**
 * One web app serves two installations (ADR 0014); the server says which one this is. This only picks the
 * screen: where the commercial service is switched off, its addresses do not exist on the server either.
 */
export function ServiceGate({ commercial, family }: ServiceGateProps) {
  const { data, isPending, refetch } = useQuery({
    queryKey: versionQueryKey,
    queryFn: ({ signal }) => fetchIsCommercial(signal),
    staleTime: Number.POSITIVE_INFINITY,
  })

  if (isPending) {
    return <LoadingScreen>Opening Poshan AI.</LoadingScreen>
  }
  if (data === undefined) {
    return <UnreachableScreen onRetry={() => void refetch()} />
  }
  return data ? commercial : family
}
