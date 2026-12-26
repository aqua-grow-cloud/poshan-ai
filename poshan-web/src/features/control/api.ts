import { z } from 'zod'
import { STAFF_MEAL_REASON, STAFF_MEAL_STATUS } from '@/components/work/words'
import { ALLERGEN, CATEGORY, keysOf } from '@/components/words/words'
import { apiCommand, apiRequest } from '@/services/api/client'
import type { Schemas } from '@/services/api/contract'
import { earningSchema, statementSchema } from '@/services/api/pay'
import { CASE_KIND } from './text'

const operator = '/api/v1/operator'
const id = encodeURIComponent
const words = z.string().nullish()
const mealStatus = z.enum(keysOf(STAFF_MEAL_STATUS))
const post = (path: string, body?: unknown) => apiCommand(`${operator}${path}`, { method: 'POST', body })

// Urgent cases
const caseSchema = z.object({
  id: z.string(),
  kind: z.enum(keysOf(CASE_KIND)),
  critical: z.boolean(),
  cause: z.string(),
  areaId: z.string(),
  market: z.string(),
  week: z.string(),
  deadline: z.string(),
  minutesLeft: z.number(),
  meals: z.number(),
  unsettledMeals: z.number(),
  owner: words,
}) satisfies z.ZodType<Schemas['CaseView']>
export type Case = z.infer<typeof caseSchema>
const caseDetailSchema = z.object({
  summary: caseSchema,
  photoPresent: z.boolean(),
  suggestion: z
    .object({ replaced: z.string(), substitute: z.string(), addedAllergens: z.array(z.enum(keysOf(ALLERGEN))) })
    .nullish()
    .transform((suggestion) => suggestion ?? undefined),
  meals: z.array(
    z.object({
      customerMealId: z.string(),
      customer: z.string(),
      name: z.string(),
      serviceDate: z.string(),
      status: mealStatus,
      settled: z.boolean(),
      conflict: words,
    }),
  ),
}) satisfies z.ZodType<Schemas['CaseDetailView']>
export type CaseDetail = z.infer<typeof caseDetailSchema>
export const casesKey = ['staff', 'cases'] as const
export const fetchCases = (signal?: AbortSignal) => apiRequest(`${operator}/cases`, z.array(caseSchema), { signal })
export const fetchCase = (caseId: string, signal?: AbortSignal) =>
  apiRequest(`${operator}/cases/${id(caseId)}`, caseDetailSchema, { signal })
const kitchenOptionSchema = z.object({
  kitchenId: z.string(),
  name: z.string(),
  freePortions: z.number(),
  brokenRules: z.array(z.string()),
}) satisfies z.ZodType<Schemas['KitchenOption']>
export const fetchCaseKitchens = (caseId: string, signal?: AbortSignal) =>
  apiRequest(`${operator}/cases/${id(caseId)}/kitchens`, z.array(kitchenOptionSchema), { signal })
export const casePhoto = (caseId: string) => `${operator}/cases/${id(caseId)}/photo`
export type CaseStep = 'take' | 'go-on' | 'substitute-approval' | 'give-up'
export const decideCase = (caseId: string, step: CaseStep) => post(`/cases/${id(caseId)}/${step}`)
export const reassignCase = (caseId: string, body: Schemas['ReassignRequest']) =>
  post(`/cases/${id(caseId)}/reassignment`, body)
export const closeCase = (caseId: string, body: Schemas['CloseRequest']) => post(`/cases/${id(caseId)}/closing`, body)

// Complaints and cancellations
const complaintSchema = z.object({
  id: z.string(),
  meal: z.string(),
  description: z.string(),
  photoPresent: z.boolean(),
  createdAt: z.string(),
})
export type Complaint = z.infer<typeof complaintSchema>
export const complaintsKey = ['staff', 'complaints'] as const
export const fetchComplaints = (signal?: AbortSignal) =>
  apiRequest(`${operator}/meal-problems`, z.array(complaintSchema), { signal })
export const complaintPhoto = (complaintId: string) => `${operator}/meal-problems/${id(complaintId)}/photo`
export const answerComplaint = (complaintId: string, body: Schemas['ProblemDecisionRequest']) =>
  post(`/meal-problems/${id(complaintId)}/decision`, body)

const cancellationSchema = z.object({
  id: z.string(),
  name: z.string(),
  email: z.string(),
  contractNo: z.string(),
  receivedAt: z.string(),
}) satisfies z.ZodType<Schemas['OpenCancellation']>
export type Cancellation = z.infer<typeof cancellationSchema>
export const cancellationsKey = ['staff', 'cancellations'] as const
export const fetchCancellations = (signal?: AbortSignal) =>
  apiRequest(`${operator}/cancellations`, z.array(cancellationSchema), { signal })
/** @param contractNo the contract that was meant, or null when there is none */
export const decideCancellation = (cancellationId: string, contractNo: string | null) =>
  post(`/cancellations/${id(cancellationId)}/decision`, { contractNo })

// Money of customers
const refundSchema = z.object({
  id: z.string(),
  market: z.string(),
  amountCents: z.number(),
  reason: z.string(),
  createdAt: z.string(),
})
export type Refund = z.infer<typeof refundSchema>
export const refundsKey = ['staff', 'refunds'] as const
export const fetchRefunds = (signal?: AbortSignal) =>
  apiRequest(`${operator}/refunds`, z.array(refundSchema), { signal })
export const decideRefund = (refundId: string, approve: boolean) => post(`/refunds/${id(refundId)}/decision`, { approve })

const openPaymentSchema = z.object({
  serviceWeekId: z.string(),
  market: z.string(),
  week: z.string(),
  amountCents: z.number(),
  retriesEndAt: z.string(),
}) satisfies z.ZodType<Schemas['OpenPaymentView']>
export const openPaymentsKey = ['staff', 'open-payments'] as const
export const fetchOpenPayments = (signal?: AbortSignal) =>
  apiRequest(`${operator}/undecided-payments`, z.array(openPaymentSchema), { signal })
export const giveUpPayment = (serviceWeekId: string) => post(`/undecided-payments/${id(serviceWeekId)}/give-up`)

// Money of partners
const partnerSchema = z.object({
  id: z.string(),
  market: z.string(),
  type: z.enum(['NUTRITIONIST', 'KITCHEN', 'DELIVERY']),
  name: z.string(),
})
export const partners = {
  queryKey: ['staff', 'partners'] as const,
  queryFn: ({ signal }: { signal: AbortSignal }) =>
    apiRequest(`${operator}/organisations`, z.array(partnerSchema), { signal }),
}
export const payKey = ['staff', 'pay'] as const
export const fetchStatements = (signal?: AbortSignal) =>
  apiRequest(`${operator}/statements`, z.array(statementSchema), { signal })
export const approveStatement = (statementId: string) => post(`/statements/${id(statementId)}/approval`)
export const recordPayment = (statementId: string, body: Schemas['PaymentRequest']) =>
  post(`/statements/${id(statementId)}/payment`, body)
export const fetchDisputes = (signal?: AbortSignal) =>
  apiRequest(`${operator}/disputed-earnings`, z.array(earningSchema), { signal })
export const decideDispute = (earningId: string, amountCents: number, answer: string) =>
  post(`/disputed-earnings/${id(earningId)}/decision`, { amountCents, answer })
export const fetchPartnerEarnings = (partnerId: string, month: string, signal?: AbortSignal) =>
  apiRequest(`${operator}/organisations/${id(partnerId)}/earnings?month=${month}`, z.array(earningSchema), { signal })
export const deduct = (partnerId: string, body: Schemas['DeductionRequest']) =>
  post(`/organisations/${id(partnerId)}/deductions`, body)

// Recalls. Every look is recorded by the server, so these are never repeated by themselves.
const tracedMealSchema = z.object({
  boxCode: z.string(),
  name: z.string(),
  serviceDate: z.string(),
  kitchen: z.string(),
  status: mealStatus,
  customer: z.string(),
  email: z.string(),
  phone: words,
  lots: z.array(z.object({ ingredientId: z.string(), ingredient: z.string(), supplier: z.string(), lotNo: z.string() })),
  lotsNotRecorded: z.array(z.string()),
}) satisfies z.ZodType<Schemas['TracedMeal']>
export type TracedMeal = z.infer<typeof tracedMealSchema>
const lotTraceSchema = z.object({
  recalled: z.boolean(),
  meals: z.array(tracedMealSchema),
  gaps: z.array(z.string()),
}) satisfies z.ZodType<Schemas['LotTrace']>
export type LotTrace = z.infer<typeof lotTraceSchema>
export const traceBox = (code: string) => apiRequest(`${operator}/trace/boxes/${id(code)}`, z.array(tracedMealSchema))
export const traceLot = (ingredientId: string, lotNo: string) =>
  apiRequest(`${operator}/trace/lots?ingredientId=${id(ingredientId)}&lotNo=${id(lotNo)}`, lotTraceSchema)
export const recallLot = (body: Schemas['RecallRequest']) =>
  apiRequest(`${operator}/recalls`, lotTraceSchema, { method: 'POST', body })

// Audit log. A search is recorded too.
const auditEntrySchema = z.object({
  id: z.string(),
  occurredAt: z.string(),
  action: z.string(),
  actorUserId: words,
  actor: words,
  organisationId: words,
  targetType: z.string(),
  targetId: words,
  details: z.record(z.string(), z.string()),
}) satisfies z.ZodType<Schemas['AuditSearchView']>
export type AuditEntry = z.infer<typeof auditEntrySchema>
export function searchAudit(criteria: Record<string, string>) {
  const given = Object.entries(criteria).filter(([, value]) => value !== '')
  return apiRequest(`${operator}/audit?${new URLSearchParams(given)}`, z.array(auditEntrySchema))
}

// Daily figures
const figuresSchema = z.object({
  day: z.string(),
  kitchenId: words,
  kitchen: words,
  confirmed: z.number(),
  waiting: z.number(),
  accepted: z.number(),
  packed: z.number(),
  onTheWay: z.number(),
  delivered: z.number(),
  failed: z.number(),
  cancelled: z.number(),
}) satisfies z.ZodType<Schemas['MealFigures']>
export type Figures = z.infer<typeof figuresSchema>
const recordSchema = z.object({
  id: z.string(),
  name: z.string(),
  category: z.enum(keysOf(CATEGORY)),
  kitchenId: words,
  kitchen: words,
  status: mealStatus,
  reason: z.enum(keysOf(STAFF_MEAL_REASON)).nullish(),
})
export type MealRecord = z.infer<typeof recordSchema>
export const figuresKey = ['staff', 'figures'] as const
export const fetchFigures = (areaId: string, from: string, to: string, signal?: AbortSignal) =>
  apiRequest(`${operator}/areas/${id(areaId)}/figures?from=${from}&to=${to}`, z.array(figuresSchema), { signal })
export const fetchRecords = (areaId: string, day: string, signal?: AbortSignal) =>
  apiRequest(`${operator}/areas/${id(areaId)}/figures/${day}/meals`, z.array(recordSchema), { signal })
