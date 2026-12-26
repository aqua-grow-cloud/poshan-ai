import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { LoadingScreen, UnreachableScreen } from '@/components/layout/ConnectionStates'
import { MarketsContext } from '@/components/market/market-context'
import { markets } from '@/services/api/markets'
import { installation } from '@/services/api/version'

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
  const { data, isPending, refetch } = useQuery(installation)

  if (isPending) {
    return <LoadingScreen>Opening Poshan AI.</LoadingScreen>
  }
  if (data === undefined) {
    return <UnreachableScreen onRetry={() => void refetch()} />
  }
  return data.commercial ? <WithMarkets>{commercial}</WithMarkets> : family
}

/** No price can be shown without its currency, so the commercial screens wait for the markets. */
function WithMarkets({ children }: { children: ReactNode }) {
  const { data, isPending, refetch } = useQuery(markets)

  if (isPending) {
    return <LoadingScreen>Opening Poshan AI.</LoadingScreen>
  }
  if (data === undefined) {
    return <UnreachableScreen onRetry={() => void refetch()} />
  }
  return <MarketsContext value={data}>{children}</MarketsContext>
}
