import { z } from 'zod'
import { ALLERGEN, CATEGORY, keysOf } from '@/components/words/words'
import { BATCH_STATUS } from '@/components/work/words'
import { apiCommand, apiRequest } from '@/services/api/client'
import type { Schemas } from '@/services/api/contract'

const id = encodeURIComponent
const kitchenPath = (kitchenId: string) => `/api/v1/kitchens/${id(kitchenId)}`
const batchPath = (kitchenId: string, batchId: string) => `${kitchenPath(kitchenId)}/batches/${id(batchId)}`
const number = z.number().nullish()
const words = z.string().nullish()

const needSchema = z.object({
  ingredientId: z.string(),
  name: z.string(),
  grams: z.number(),
  gramsWithWaste: z.number(),
}) satisfies z.ZodType<Schemas['NeedView']>
export type Need = z.infer<typeof needSchema>

const batchSchema = z.object({
  id: z.string(),
  name: z.string(),
  category: z.enum(keysOf(CATEGORY)),
  serviceDate: z.string(),
  productionDate: z.string(),
  readyBy: z.string(),
  portions: z.number(),
  status: z.enum(keysOf(BATCH_STATUS)),
  respondBy: words,
  payCents: number,
  held: z.boolean(),
  changeNote: words,
  allergens: z.array(z.enum(keysOf(ALLERGEN))),
  portionG: z.number(),
  packaging: z.string(),
  steps: z.array(z.string()),
  minCoreCelsius: number,
  maxStorageCelsius: number,
  needs: z.array(needSchema),
  lots: z.array(z.object({ ingredientId: z.string(), supplier: z.string(), lotNo: z.string() })),
  coreCelsius: number,
  chilledCelsius: number,
  temperatureProblem: words,
}) satisfies z.ZodType<Schemas['KitchenBatchView']>
export type Batch = z.infer<typeof batchSchema>

/** Everything of one kitchen. A change to its work may show up in each of its lists. */
export const kitchenKey = (kitchenId: string) => ['kitchen', kitchenId] as const

export const fetchProposals = (kitchenId: string, signal?: AbortSignal) =>
  apiRequest(`${kitchenPath(kitchenId)}/proposals`, z.array(batchSchema), { signal })
export const acceptWork = (kitchenId: string, batchId: string, portions: number) =>
  apiCommand(`${batchPath(kitchenId, batchId)}/acceptance`, { method: 'POST', body: { portions } })
export const refuseWork = (kitchenId: string, batchId: string, reason: string) =>
  apiCommand(`${batchPath(kitchenId, batchId)}/rejection`, { method: 'POST', body: { reason } })

/** The accepted work of these production days. */
export const schedule = (kitchenId: string, from: string, to: string) => ({
  queryKey: [...kitchenKey(kitchenId), 'schedule', from, to],
  queryFn: ({ signal }: { signal: AbortSignal }) =>
    apiRequest(`${kitchenPath(kitchenId)}/schedule?${new URLSearchParams({ from, to })}`, z.array(batchSchema), { signal }),
})
export const shoppingList = (kitchenId: string, from: string, to: string) => ({
  queryKey: [...kitchenKey(kitchenId), 'shopping', from, to],
  queryFn: ({ signal }: { signal: AbortSignal }) =>
    apiRequest(`${kitchenPath(kitchenId)}/shopping-list?${new URLSearchParams({ from, to })}`, z.array(needSchema), {
      signal,
    }),
})

export const startCooking = (kitchenId: string, batchId: string) =>
  apiCommand(`${batchPath(kitchenId, batchId)}/start`, { method: 'POST' })
export const changeSeen = (kitchenId: string, batchId: string) =>
  apiCommand(`${batchPath(kitchenId, batchId)}/change-seen`, { method: 'POST' })
export const recordLot = (kitchenId: string, batchId: string, body: Schemas['LotRequest']) =>
  apiCommand(`${batchPath(kitchenId, batchId)}/lots`, { method: 'POST', body })
export const recordTemperatures = (kitchenId: string, batchId: string, body: Schemas['MeasureRequest']) =>
  apiCommand(`${batchPath(kitchenId, batchId)}/temperatures`, { method: 'POST', body })

export type Problem = {
  reason: string
  portions: string
  note: string
  replacement: { missing: string; substitute: string } | null
  photo: File | null
}
export function reportProblem(kitchenId: string, batchId: string, problem: Problem) {
  const body = new FormData()
  body.set('reason', problem.reason)
  body.set('portions', problem.portions)
  body.set('note', problem.note)
  if (problem.replacement) {
    body.set('replaceId', problem.replacement.missing)
    body.set('substituteId', problem.replacement.substitute)
  }
  if (problem.photo) {
    body.set('file', problem.photo)
  }
  return apiCommand(`${batchPath(kitchenId, batchId)}/problem`, { method: 'POST', body })
}
