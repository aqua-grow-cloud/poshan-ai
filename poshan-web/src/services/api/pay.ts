import { z } from 'zod'
import type { Schemas } from './contract'

const earningKind = z.enum(['PORTION_COOKED', 'BOX_DELIVERED', 'PORTION_CONTENT', 'DEDUCTION'])

/** One piece of work that a partner is paid for, or something taken off. */
export const earningSchema = z.object({
  id: z.string(),
  organisationId: z.string(),
  organisation: z.string(),
  market: z.string(),
  kind: earningKind,
  day: z.string(),
  description: z.string(),
  amountCents: z.number(),
  status: z.enum(['OPEN', 'DISPUTED']),
  dispute: z.string().nullish(),
  answer: z.string().nullish(),
  statementId: z.string().nullish(),
}) satisfies z.ZodType<Schemas['EarningView']>
export type Earning = z.infer<typeof earningSchema>

/** What a partner gets for one month. */
export const statementSchema = z.object({
  id: z.string(),
  organisationId: z.string(),
  organisation: z.string(),
  market: z.string(),
  month: z.string(),
  status: z.enum(['DRAFT', 'APPROVED', 'PAID']),
  totalCents: z.number(),
  lines: z.array(
    z.object({
      kind: earningKind,
      description: z.string(),
      quantity: z.number(),
      unitCents: z.number(),
      totalCents: z.number(),
    }),
  ),
  payable: z.boolean(),
  paidOn: z.string().nullish(),
  bankReference: z.string().nullish(),
}) satisfies z.ZodType<Schemas['StatementView']>
export type Statement = z.infer<typeof statementSchema>
