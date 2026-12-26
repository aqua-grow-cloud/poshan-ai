import { useContext } from 'react'
import { type Formats, formatsOf } from '@/components/words/format'
import type { Market } from '@/services/api/markets'
import { MarketScopeContext, MarketsContext } from './market-context'

export function useMarkets(): Market[] {
  const markets = useContext(MarketsContext)
  if (!markets) {
    throw new Error('Markets are known only inside <ServiceGate>')
  }
  return markets
}

/** A market: the one given, or the one the page around it is about. */
export function useMarket(code?: string): Market {
  const scope = useContext(MarketScopeContext)
  return marketIn(useMarkets(), code ?? scope)
}

function marketIn(markets: Market[], code: string | undefined): Market {
  if (code === undefined) {
    throw new Error('This needs a market or a <MarketScope> around it')
  }
  const market = markets.find((item) => item.code === code)
  if (!market) {
    // Guessing a currency would show a wrong price.
    throw new Error(`Unknown market ${code}`)
  }
  return market
}

/** For lists in which every item can belong to another market. */
export function useFormatsOf(): (code: string) => Formats {
  const markets = useMarkets()
  return (code) => formatsOf(marketIn(markets, code))
}

/** Amounts and times of a market: the one given, or the one the page around it is about. */
export const useFormats = (code?: string): Formats => formatsOf(useMarket(code))
