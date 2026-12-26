import { z } from 'zod'
import { CATEGORY, keysOf, WINDOW } from '@/components/words/words'
import { BATCH_STATUS, RUN_STATUS, STOP_STATUS } from '@/components/work/words'
import { apiCommand, apiRequest } from '@/services/api/client'
import type { Schemas } from '@/services/api/contract'
import { OFFER_STATUS } from './text'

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

// Who drives what
const runSchema = z.object({
  id: z.string(),
  code: z.string(),
  status: z.enum(keysOf(RUN_STATUS)),
  kitchen: z.string(),
  serviceDate: z.string(),
  window: z.enum(keysOf(WINDOW)),
  pickupAt: z.string(),
  minutes: z.number(),
  tooLong: z.boolean(),
  courier: words,
  driver: words,
  assignNote: words,
  note: words,
  stops: z.array(
    z.object({
      id: z.string(),
      boxCode: z.string(),
      postcode: z.string(),
      status: z.enum(keysOf(STOP_STATUS)),
      finishedAt: words,
      proof: z.enum(['CODE', 'PHOTO']).nullish(),
      failure: words,
      note: words,
    }),
  ),
  offers: z.array(
    z.object({
      courier: z.string(),
      status: z.enum(keysOf(OFFER_STATUS)),
      sentAt: z.string(),
      respondBy: z.string(),
      answer: words,
    }),
  ),
})
export type PlannedRun = z.infer<typeof runSchema>
export const runsKey = ['staff', 'runs'] as const
export const fetchRuns = (areaId: string, week: string, signal?: AbortSignal) =>
  apiRequest(`${operator}/areas/${id(areaId)}/runs/${week}`, z.array(runSchema), { signal })
const runPath = (runId: string) => `${operator}/runs/${id(runId)}`
export const confirmRun = (runId: string) => apiCommand(`${runPath(runId)}/confirmation`, { method: 'POST' })
/** @param runId the run that gets the box, or null for a new one */
export const moveBox = (code: string, runId: string | null) =>
  apiCommand(`${operator}/boxes/${id(code)}/move`, { method: 'POST', body: { runId } })

const courierSchema = z.object({
  organisationId: z.string(),
  name: z.string(),
  worksThen: z.boolean(),
  obstacles: z.array(z.string()),
}) satisfies z.ZodType<Schemas['CourierOption']>
export const fetchCouriers = (runId: string, signal?: AbortSignal) =>
  apiRequest(`${runPath(runId)}/couriers`, z.array(courierSchema), { signal })
export const offerRun = (runId: string, courierIds: string[]) =>
  apiCommand(`${runPath(runId)}/offers`, { method: 'POST', body: { courierIds } })
export const assignCourier = (runId: string, body: Schemas['AssignRequest']) =>
  apiCommand(`${runPath(runId)}/assignment`, { method: 'POST', body })
export const takeRunBack = (runId: string, reason: string) =>
  apiCommand(`${runPath(runId)}/take-back`, { method: 'POST', body: { reason } })
export const photoUrl = (deliveryId: string) => `${operator}/deliveries/${id(deliveryId)}/photo`
