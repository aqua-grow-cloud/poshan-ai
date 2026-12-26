import { z } from 'zod'
import { CATEGORY, keysOf } from '@/components/words/words'
import { BATCH_STATUS } from '@/components/work/words'
import { apiCommand, apiRequest } from '@/services/api/client'
import type { Schemas } from '@/services/api/contract'

const operator = '/api/v1/operator'
const id = encodeURIComponent
const words = z.string().nullish()

const areaSchema = z.object({ id: z.string(), name: z.string() })
export type Area = z.infer<typeof areaSchema>
export const areas = {
  queryKey: ['areas'] as const,
  queryFn: ({ signal }: { signal: AbortSignal }) =>
    apiRequest('/api/v1/organisations/areas', z.array(areaSchema), { signal }),
}

// Who cooks what
const batchSchema = z.object({
  id: z.string(),
  kitchenId: z.string(),
  kitchen: z.string(),
  name: z.string(),
  category: z.enum(keysOf(CATEGORY)),
  serviceDate: z.string(),
  productionDate: z.string(),
  portions: z.number(),
  status: z.enum(keysOf(BATCH_STATUS)),
  why: z.string(),
  reason: words,
  respondBy: words,
  held: z.boolean(),
}) satisfies z.ZodType<Schemas['OperatorBatchView']>
export type PlannedBatch = z.infer<typeof batchSchema>
const allocationSchema = z.object({
  confirmedPortions: z.number(),
  allocatedPortions: z.number(),
  openPortions: z.number(),
  decideBy: z.string(),
  batches: z.array(batchSchema),
}) satisfies z.ZodType<Schemas['AllocationView']>
export type Allocation = z.infer<typeof allocationSchema>

export const allocationKey = ['staff', 'allocation'] as const
const allocationPath = (areaId: string, week: string) => `${operator}/areas/${id(areaId)}/allocation/${week}`
export const fetchAllocation = (areaId: string, week: string, signal?: AbortSignal) =>
  apiRequest(allocationPath(areaId, week), allocationSchema, { signal })
export const askKitchens = (areaId: string, week: string) =>
  apiCommand(`${allocationPath(areaId, week)}/confirmation`, { method: 'POST' })

const kitchenOptionSchema = z.object({
  kitchenId: z.string(),
  name: z.string(),
  freePortions: z.number(),
  brokenRules: z.array(z.string()),
}) satisfies z.ZodType<Schemas['KitchenOption']>
export const fetchKitchenOptions = (batchId: string, signal?: AbortSignal) =>
  apiRequest(`${operator}/batches/${id(batchId)}/kitchens`, z.array(kitchenOptionSchema), { signal })
export const moveWork = (batchId: string, body: Schemas['MoveRequest']) =>
  apiCommand(`${operator}/batches/${id(batchId)}/move`, { method: 'POST', body })
