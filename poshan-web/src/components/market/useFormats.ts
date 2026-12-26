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

/** For lists in which every item can belong to another market. */
export function useFormatsOf(): (code: string) => Formats {
  const markets = useMarkets()
  return (code) => {
    const market = markets.find((item) => item.code === code)
    if (!market) {
      // Guessing a currency would show a wrong price.
      throw new Error(`Unknown market ${code}`)
    }
    return formatsOf(market)
  }
}

/** Amounts and times of a market: the one given, or the one the page around it is about. */
export function useFormats(code?: string): Formats {
  const scope = useContext(MarketScopeContext)
  const formats = useFormatsOf()
  const chosen = code ?? scope
  if (chosen === undefined) {
    throw new Error('useFormats needs a market or a <MarketScope> around it')
  }
  return formats(chosen)
}
