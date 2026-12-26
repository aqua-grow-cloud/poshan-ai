import { z } from 'zod'
import { apiRequest } from './client'
import type { Schemas } from './contract'

const marketSchema = z.object({
  code: z.string(),
  name: z.string(),
  currency: z.string(),
  timeZone: z.string(),
  postcodeExample: z.string(),
  open: z.boolean(),
}) satisfies z.ZodType<Schemas['MarketView']>
export type Market = z.infer<typeof marketSchema>

/** The countries this installation works in. They change only with a new configuration. */
export const markets = {
  queryKey: ['markets'] as const,
  queryFn: ({ signal }: { signal: AbortSignal }) => apiRequest('/api/v1/markets', z.array(marketSchema), { signal }),
  staleTime: Infinity,
}
