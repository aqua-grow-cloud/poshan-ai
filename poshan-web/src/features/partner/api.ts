import { z } from 'zod'
import { apiCommand, apiRequest } from '@/services/api/client'
import type { Schemas } from '@/services/api/contract'
import { earningSchema, statementSchema } from '@/services/api/pay'
import { organisationPath, organisationRoleSchema, organisationTypeSchema } from '@/services/api/work'

type Values<T extends string> = readonly [T, ...T[]]
const enumOf = <T extends string>(...values: Values<T>) => z.enum(values)

export const documentTypeSchema = enumOf<Schemas['DocumentView']['type']>(
  'QUALIFICATION',
  'FOOD_BUSINESS_REGISTRATION',
  'HYGIENE_PLAN',
  'INSURANCE',
  'STAFF_INSTRUCTION',
  'IDENTITY',
  'DRIVING_LICENCE',
  'COOLING_EQUIPMENT',
  'OTHER',
)
export type DocumentType = z.infer<typeof documentTypeSchema>
export const vehicleSchema = z.enum(['BICYCLE', 'MOTORCYCLE', 'CAR', 'VAN'])
export const statusSchema = z.enum(['DRAFT', 'SUBMITTED', 'MORE_NEEDED', 'APPROVED', 'REJECTED', 'SUSPENDED'])
export type VerificationStatus = z.infer<typeof statusSchema>
const weekdaySchema = z.enum(['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'])
const windowSchema = z.enum(['EVENING_BEFORE', 'MORNING', 'MIDDAY'])
const categorySchema = z.enum(['BREAKFAST', 'MORNING_DRINK', 'LUNCH', 'AFTERNOON_SNACK', 'DINNER'])

const documentSchema = z.object({
  id: z.string(),
  type: documentTypeSchema,
  fileName: z.string(),
  issuedOn: z.string(),
  expiresOn: z.string().nullish(),
  result: z.enum(['PASSED', 'FAILED']).nullish(),
  validUntil: z.string().nullish(),
}) satisfies z.ZodType<Schemas['DocumentView']>
export type PartnerDocument = z.infer<typeof documentSchema>

const verificationSchema = z.object({
  id: z.string(),
  organisationId: z.string(),
  organisationName: z.string(),
  market: z.string(),
  type: organisationTypeSchema,
  kitchenId: z.string().nullish(),
  kitchenName: z.string().nullish(),
  status: statusSchema,
  reason: z.string().nullish(),
  legalName: z.string().nullish(),
  taxNumber: z.string().nullish(),
  salesTaxNumber: z.string().nullish(),
  accountEnding: z.string().nullish(),
  bankCode: z.string().nullish(),
  foodLicence: z.string().nullish(),
  publicTitle: z.string().nullish(),
  qualification: z.string().nullish(),
  issuer: z.string().nullish(),
  vehicle: vehicleSchema.nullish(),
  insulatedTransport: z.boolean(),
  documents: z.array(documentSchema),
  missingDocuments: z.array(documentTypeSchema),
}) satisfies z.ZodType<Schemas['VerificationView']>
export type Verification = z.infer<typeof verificationSchema>
const verifications = z.array(verificationSchema)

// Applying and being checked
export const verificationsKey = (organisationId: string) => ['organisation', organisationId, 'verifications'] as const
export const fetchVerifications = (organisationId: string, signal?: AbortSignal) =>
  apiRequest(`${organisationPath(organisationId)}/verifications`, verifications, { signal })
export const fetchPartnerTermsVersion = async (signal?: AbortSignal) =>
  (await apiRequest('/api/v1/registration/terms', z.object({ partnerTermsVersion: z.string() }), { signal }))
    .partnerTermsVersion
export const apply = (body: Schemas['ApplyRequest']) =>
  apiRequest('/api/v1/organisations', z.object({ id: z.string(), type: organisationTypeSchema }), { method: 'POST', body })

const verificationPath = (id: string) => `/api/v1/verifications/${encodeURIComponent(id)}`
export const documentPath = (verificationId: string, documentId: string) =>
  `${verificationPath(verificationId)}/documents/${encodeURIComponent(documentId)}`
export const saveDetails = (id: string, body: Schemas['DetailsRequest']) =>
  apiCommand(`${verificationPath(id)}/details`, { method: 'PUT', body })
export const submitVerification = (id: string, termsVersion: string) =>
  apiCommand(`${verificationPath(id)}/submit`, { method: 'POST', body: { termsVersion } })
export type NewDocument = { type: DocumentType; issuedOn: string; expiresOn: string; file: File }
export function uploadDocument(id: string, { type, issuedOn, expiresOn, file }: NewDocument) {
  const query = new URLSearchParams({ type, issuedOn, ...(expiresOn ? { expiresOn } : {}) })
  const body = new FormData()
  body.set('file', file)
  return apiCommand(`${verificationPath(id)}/documents?${query}`, { method: 'POST', body })
}

// Kitchens
export const createKitchen = (organisationId: string, body: Schemas['KitchenRequest']) =>
  apiCommand(`${organisationPath(organisationId)}/kitchens`, { method: 'POST', body })

/** The server sends 07:00:00, a time field wants 07:00. */
const clockTime = z.string().transform((value) => value.slice(0, 5))
const setupSchema = z.object({
  dailyPortions: z.number(),
  hours: z.array(z.object({ weekday: weekdaySchema, opens: clockTime, closes: clockTime })),
  categories: z.array(z.object({ category: categorySchema, maxPortions: z.number().nullish() })),
  cuisines: z.array(z.string()),
  diets: z.array(z.enum(['VEGETARIAN', 'VEGAN'])),
  days: z.array(z.object({ day: z.string(), portions: z.number() })),
  bookedPortions: z.record(z.string(), z.number()),
})
export type KitchenSetup = z.infer<typeof setupSchema>
const setupPath = (kitchenId: string) => `/api/v1/kitchens/${encodeURIComponent(kitchenId)}/setup`
export const setupKey = (kitchenId: string) => ['kitchen', kitchenId, 'setup'] as const
export const fetchSetup = (kitchenId: string, signal?: AbortSignal) =>
  apiRequest(setupPath(kitchenId), setupSchema, { signal })
export const saveSetup = (kitchenId: string, body: Schemas['KitchenSetupInput']) =>
  apiCommand(setupPath(kitchenId), { method: 'PUT', body })

// Delivery times
const slotSchema = z.object({ areaId: z.string(), window: windowSchema, weekday: weekdaySchema }) satisfies z.ZodType<
  Schemas['CourierSlot']
>
export type Slot = z.infer<typeof slotSchema>
export const timesKey = (organisationId: string) => ['organisation', organisationId, 'times'] as const
/** Only the areas of the partner's own country: it cannot work in others. */
export async function fetchTimes(organisationId: string, market: string, signal?: AbortSignal) {
  const [areas, slots] = await Promise.all([
    apiRequest('/api/v1/organisations/areas', z.array(z.object({ id: z.string(), name: z.string(), market: z.string() })), {
      signal,
    }),
    apiRequest(`${organisationPath(organisationId)}/availability`, z.array(slotSchema), { signal }),
  ])
  return { areas: areas.filter((area) => area.market === market), slots }
}
export const saveTimes = (organisationId: string, slots: Slot[]) =>
  apiCommand(`${organisationPath(organisationId)}/availability`, { method: 'PUT', body: { slots } })

// Colleagues
const colleagueSchema = z.object({
  userId: z.string(),
  displayName: z.string(),
  role: organisationRoleSchema,
  mayAcceptWork: z.boolean(),
  hygieneConfirmed: z.boolean(),
  kitchenIds: z.array(z.string()),
}) satisfies z.ZodType<Schemas['ColleagueView']>
export type Colleague = z.infer<typeof colleagueSchema>
const invitationSchema = z.object({
  id: z.string(),
  email: z.string(),
  role: organisationRoleSchema,
  mayAcceptWork: z.boolean(),
  kitchenIds: z.array(z.string()),
  expiresAt: z.string(),
}) satisfies z.ZodType<Schemas['OrganisationInvitationView']>
export type Invitation = z.infer<typeof invitationSchema>

export const colleaguesKey = (organisationId: string) => ['organisation', organisationId, 'colleagues'] as const
export async function fetchColleagues(organisationId: string, signal?: AbortSignal) {
  const path = organisationPath(organisationId)
  const [colleagues, invitations] = await Promise.all([
    apiRequest(`${path}/members`, z.array(colleagueSchema), { signal }),
    apiRequest(`${path}/invitations`, z.array(invitationSchema), { signal }),
  ])
  return { colleagues, invitations }
}
export type Access = { mayAcceptWork: boolean; kitchenIds: string[] }
const memberPath = (organisationId: string, userId: string) =>
  `${organisationPath(organisationId)}/members/${encodeURIComponent(userId)}`
export const saveAccess = (organisationId: string, userId: string, body: Access) =>
  apiCommand(`${memberPath(organisationId, userId)}/access`, { method: 'PUT', body })
export const removeColleague = (organisationId: string, userId: string) =>
  apiCommand(memberPath(organisationId, userId), { method: 'DELETE' })
export const invite = (organisationId: string, body: Schemas['InviteRequest']) =>
  apiCommand(`${organisationPath(organisationId)}/invitations`, { method: 'POST', body })
export const withdrawInvitation = (organisationId: string, invitationId: string) =>
  apiCommand(`${organisationPath(organisationId)}/invitations/${encodeURIComponent(invitationId)}`, { method: 'DELETE' })

// Platform staff
export const checksKey = ['staff', 'verifications'] as const
export const fetchChecks = (status: VerificationStatus, signal?: AbortSignal) =>
  apiRequest(`/api/v1/operator/verifications?status=${status}`, verifications, { signal })
export const checkDocument = (verificationId: string, documentId: string, body: Schemas['CheckDocumentRequest']) =>
  apiCommand(
    `/api/v1/operator/verifications/${encodeURIComponent(verificationId)}/documents/${encodeURIComponent(documentId)}/check`,
    { method: 'POST', body },
  )
export const decide = (verificationId: string, body: Schemas['DecisionRequest']) =>
  apiCommand(`/api/v1/operator/verifications/${encodeURIComponent(verificationId)}/decision`, { method: 'POST', body })

// Pay
const organisation = (organisationId: string) => `/api/v1/organisations/${encodeURIComponent(organisationId)}`
export const payKey = (organisationId: string) => ['work', organisationId, 'pay'] as const
export const fetchStatements = (organisationId: string, signal?: AbortSignal) =>
  apiRequest(`${organisation(organisationId)}/statements`, z.array(statementSchema), { signal })
export const fetchEarnings = (organisationId: string, month: string, signal?: AbortSignal) =>
  apiRequest(`${organisation(organisationId)}/earnings?month=${month}`, z.array(earningSchema), { signal })
export const disputeEarning = (organisationId: string, earningId: string, note: string) =>
  apiCommand(`${organisation(organisationId)}/earnings/${encodeURIComponent(earningId)}/dispute`, {
    method: 'POST',
    body: { note },
  })
