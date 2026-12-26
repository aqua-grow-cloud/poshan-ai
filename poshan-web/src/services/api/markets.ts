import { z } from 'zod'
import { apiRequest } from './client'
import type { Schemas } from './contract'

const numberRule = z.object({ name: z.string(), pattern: z.string(), looks: z.string().nullish() })

const marketSchema = z.object({
  code: z.string(),
  name: z.string(),
  currency: z.string(),
  timeZone: z.string(),
  postcodeName: z.string(),
  postcodePattern: z.string(),
  postcodeExample: z.string(),
  regions: z.array(z.string()),
  addressForm: z.enum(['STREET_AND_NUMBER', 'BUILDING_AND_STREET']),
  bankAccount: z.enum(['IBAN', 'ACCOUNT_AND_IFSC']),
  paymentNoticeHours: z.number(),
  foodLicence: z
    .object({ name: z.string(), label: z.string(), pattern: z.string(), looks: z.string(), own: z.string().nullish() })
    .nullish()
    .transform((licence) => licence ?? undefined),
  vegetarianMark: z.boolean(),
  allergens: z.record(z.string(), z.string()),
  taxName: z.string(),
  taxRates: z.array(z.number()),
  partnerTaxNumber: numberRule,
  partnerSalesTaxNumber: numberRule.nullish().transform((rule) => rule ?? undefined),
  open: z.boolean(),
}) satisfies z.ZodType<Schemas['MarketView']>
export type Market = z.infer<typeof marketSchema>

/** The countries this installation works in. They change only with a new configuration. */
export const markets = {
  queryKey: ['markets'] as const,
  queryFn: ({ signal }: { signal: AbortSignal }) => apiRequest('/api/v1/markets', z.array(marketSchema), { signal }),
  staleTime: Infinity,
}
