import { z } from 'zod'
import { apiRequest } from './client'
import type { Schemas } from './contract'

const legalText = z.object({ version: z.string(), draft: z.boolean(), text: z.string() })
export type LegalText = z.infer<typeof legalText>

const legalSchema = z.object({
  market: z.string(),
  seller: z.string(),
  companyDetails: z.string(),
  customerCare: z.string(),
  complaintsContact: z.string(),
  customerTerms: legalText,
  partnerTerms: legalText,
  privacy: legalText,
}) satisfies z.ZodType<Schemas['LegalView']>

export type Legal = z.infer<typeof legalSchema>

/** The legal texts of one country, open or not, and who is behind the service there. */
export const legalOf = (market: string) => ({
  queryKey: ['legal', market] as const,
  queryFn: ({ signal }: { signal: AbortSignal }) =>
    apiRequest(`/api/v1/markets/${encodeURIComponent(market)}/legal`, legalSchema, { signal }),
})
