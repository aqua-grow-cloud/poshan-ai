import { z } from 'zod'
import { keysOf } from '@/components/words/words'
import { RUN_STATUS, STOP_STATUS } from '@/components/work/words'
import { apiCommand, apiRequest } from '@/services/api/client'
import type { Schemas } from '@/services/api/contract'
import { organisationPath, organisationRoleSchema } from '@/services/api/work'
import type { AtTheDoor } from './proofQueue'
import { FAILURE } from './text'

const id = encodeURIComponent
const words = z.string().nullish()

export const deliveryKey = (organisationId: string) => ['organisation', organisationId, 'delivery'] as const

const colleaguesSchema = z.object({
  members: z.array(z.object({ userId: z.string(), displayName: z.string(), role: organisationRoleSchema })),
})
export const colleagues = (organisationId: string) => ({
  queryKey: [...deliveryKey(organisationId), 'colleagues'],
  queryFn: async ({ signal }: { signal: AbortSignal }) =>
    (await apiRequest(organisationPath(organisationId), colleaguesSchema, { signal })).members,
})

// Offers
const offerSchema = z.object({
  id: z.string(),
  kitchen: z.string(),
  kitchenAddress: z.string(),
  postcodes: z.array(z.string()),
  boxes: z.number(),
  pickupAt: z.string(),
  windowFrom: z.string(),
  windowTo: z.string(),
  payPerBoxCents: z.number(),
  payTotalCents: z.number(),
  respondBy: z.string(),
}) satisfies z.ZodType<Schemas['OfferView']>
export type Offer = z.infer<typeof offerSchema>
const offersPath = (organisationId: string) => `${organisationPath(organisationId)}/delivery-offers`
export const offers = (organisationId: string) => ({
  queryKey: [...deliveryKey(organisationId), 'offers'],
  queryFn: ({ signal }: { signal: AbortSignal }) =>
    apiRequest(offersPath(organisationId), z.array(offerSchema), { signal }),
})
/** @param driverId who drives, or null for the caller */
export const acceptOffer = (organisationId: string, offerId: string, driverId: string | null) =>
  apiCommand(`${offersPath(organisationId)}/${id(offerId)}/acceptance`, { method: 'POST', body: { driverId } })
export const refuseOffer = (organisationId: string, offerId: string, reason: string | null) =>
  apiCommand(`${offersPath(organisationId)}/${id(offerId)}/rejection`, { method: 'POST', body: { reason } })

// Runs
const stopSchema = z.object({
  id: z.string(),
  stopNo: z.number(),
  boxCode: z.string(),
  postcode: z.string(),
  status: z.enum(keysOf(STOP_STATUS)),
  scannedByKitchen: z.boolean(),
  scannedByDriver: z.boolean(),
  expectedAt: words,
  contactedAt: words,
  finishedAt: words,
  failure: z.enum(keysOf(FAILURE)).nullish(),
  note: words,
  address: z
    .object({
      recipientName: z.string(),
      street: z.string(),
      houseNumber: z.string(),
      postcode: z.string(),
      city: z.string(),
      phone: words,
      instructions: words,
      unattendedAllowed: z.boolean(),
    })
    .nullish(),
})
export type Stop = z.infer<typeof stopSchema>
const runSchema = z.object({
  id: z.string(),
  code: z.string(),
  status: z.enum(keysOf(RUN_STATUS)),
  kitchen: z.string(),
  kitchenAddress: z.string(),
  kitchenPhone: words,
  takenOver: z.boolean(),
  serviceDate: z.string(),
  pickupAt: z.string(),
  windowFrom: z.string(),
  windowTo: z.string(),
  driver: words,
  mine: z.boolean(),
  kitchenConfirmed: z.boolean(),
  driverConfirmed: z.boolean(),
  stops: z.array(stopSchema),
})
export type Run = z.infer<typeof runSchema>
const runsPath = (organisationId: string) => `${organisationPath(organisationId)}/runs`
const runPath = (organisationId: string, runId: string) => `${runsPath(organisationId)}/${id(runId)}`
export const runs = (organisationId: string) => ({
  queryKey: [...deliveryKey(organisationId), 'runs'],
  queryFn: ({ signal }: { signal: AbortSignal }) => apiRequest(runsPath(organisationId), z.array(runSchema), { signal }),
})

export const changeDriver = (organisationId: string, runId: string, driverId: string) =>
  apiCommand(`${runPath(organisationId, runId)}/driver`, { method: 'PUT', body: { driverId } })
export const giveBack = (organisationId: string, runId: string, reason: string) =>
  apiCommand(`${runPath(organisationId, runId)}/withdrawal`, { method: 'POST', body: { reason } })
export const takeBox = (organisationId: string, runId: string, boxCode: string) =>
  apiCommand(`${runPath(organisationId, runId)}/boxes`, { method: 'POST', body: { boxCode } })
export const confirmReceipt = (organisationId: string, runId: string, body: Schemas['ReceiptRequest']) =>
  apiCommand(`${runPath(organisationId, runId)}/receipt`, { method: 'POST', body })
export const startRun = (organisationId: string, runId: string) =>
  apiCommand(`${runPath(organisationId, runId)}/start`, { method: 'POST' })
export const orderStops = (organisationId: string, runId: string, stopIds: string[]) =>
  apiCommand(`${runPath(organisationId, runId)}/order`, { method: 'PUT', body: { stopIds } })
export const breakDown = (organisationId: string, runId: string, reason: string) =>
  apiCommand(`${runPath(organisationId, runId)}/breakdown`, { method: 'POST', body: { reason } })
export const recordContact = (organisationId: string, runId: string, stopId: string) =>
  apiCommand(`${runPath(organisationId, runId)}/stops/${id(stopId)}/contact`, { method: 'POST' })

/** @param isLate whether it happened earlier; the server then needs to know when */
export function sendProof(proof: AtTheDoor, isLate: boolean) {
  const body = new FormData()
  for (const [name, value] of Object.entries(proof.fields)) {
    body.set(name, value)
  }
  if (isLate) {
    body.set('at', proof.at)
  }
  if (proof.photo) {
    body.set('file', new File([proof.photo.data], 'photo', { type: proof.photo.type }))
  }
  return apiCommand(`${runPath(proof.organisationId, proof.runId)}/stops/${id(proof.stopId)}/${proof.kind}`, {
    method: 'POST',
    body,
  })
}
