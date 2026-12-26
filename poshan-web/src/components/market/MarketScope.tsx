import type { ReactNode } from 'react'
import { MarketScopeContext } from './market-context'

/** Everything inside shows amounts and times of this market, unless it names another one. */
export const MarketScope = ({ code, children }: { code: string; children: ReactNode }) => (
  <MarketScopeContext value={code}>{children}</MarketScopeContext>
)
