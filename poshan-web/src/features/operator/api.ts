import { z } from 'zod'
import type { Schemas } from '@/services/api/contract'
import { apiCommand, apiRequest } from '@/services/api/client'
import { invitationSchema, type IssuedLink, issuedLinkSchema, memberSchema } from '@/services/api/families'

const familySummarySchema = z.object({
  id: z.string(),
  name: z.string(),
  createdAt: z.string(),
  memberCount: z.number(),
  pendingInvitationCount: z.number(),
}) satisfies z.ZodType<Schemas['FamilySummaryView']>

const familySchema = z.object({
  id: z.string(),
  name: z.string(),
  description: z.string().nullish(),
}) satisfies z.ZodType<Schemas['FamilyView']>

const familyDetailSchema = z.object({
  family: familySchema,
  members: z.array(memberSchema),
  invitations: z.array(invitationSchema),
}) satisfies z.ZodType<Schemas['FamilyDetailView']>

export type FamilySummary = z.infer<typeof familySummarySchema>
export type FamilyDetail = z.infer<typeof familyDetailSchema>

const base = '/api/v1/operator/families'

export const fetchFamilies = (signal?: AbortSignal) => apiRequest(base, z.array(familySummarySchema), { signal })

export const createFamily = (name: string, description: string) =>
  apiRequest(base, familySchema, { method: 'POST', body: { name, description: description || undefined } })

export const fetchFamilyDetail = (familyId: string, signal?: AbortSignal) =>
  apiRequest(`${base}/${familyId}`, familyDetailSchema, { signal })

export const removeFamilyMember = ({ familyId, userId }: { familyId: string; userId: string }) =>
  apiCommand(`${base}/${familyId}/members/${userId}`, { method: 'DELETE' })

export const createAdminInvitation = (familyId: string, label: string): Promise<IssuedLink> =>
  apiRequest(`${base}/${familyId}/invitations`, issuedLinkSchema, { method: 'POST', body: { label } })

export const renewAdminInvitation = (familyId: string, invitationId: string): Promise<IssuedLink> =>
  apiRequest(`${base}/${familyId}/invitations/${invitationId}/renew`, issuedLinkSchema, { method: 'POST' })

export const revokeAdminInvitation = (familyId: string, invitationId: string) =>
  apiCommand(`${base}/${familyId}/invitations/${invitationId}`, { method: 'DELETE' })
