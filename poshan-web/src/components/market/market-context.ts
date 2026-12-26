import { createContext } from 'react'
import type { Market } from '@/services/api/markets'

/** Every market this installation works in; there from the start of the commercial service. */
export const MarketsContext = createContext<Market[] | undefined>(undefined)

/** The code of the market a part of the page is about. */
export const MarketScopeContext = createContext<string | undefined>(undefined)
