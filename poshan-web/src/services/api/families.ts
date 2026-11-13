import { z } from 'zod'
import { ApiError, apiRequest } from './client'
import type { Schemas } from './contract'

const role = z.enum(['FAMILY_ADMIN', 'FAMILY_MEMBER'])

export const myFamilySchema = z.object({ id: z.string(), name: z.string(), role }) satisfies z.ZodType<Schemas['MyFamilyView']>

export const memberSchema = z.object({
  userId: z.string(),
  displayName: z.string(),
  role,
  joinedAt: z.string(),
}) satisfies z.ZodType<Schemas['MemberView']>

export const invitationSchema = z.object({
  id: z.string(),
  role,
  label: z.string().nullish(),
  state: z.enum(['PENDING', 'EXPIRED', 'ACCEPTED', 'REVOKED']),
  expiresAt: z.string(),
}) satisfies z.ZodType<Schemas['InvitationView']>

export const issuedLinkSchema = z.object({
  invitation: invitationSchema,
  joinUrl: z.string(),
}) satisfies z.ZodType<Schemas['InvitationLinkResponse']>

export type MyFamily = z.infer<typeof myFamilySchema>
export type Member = z.infer<typeof memberSchema>
export type Invitation = z.infer<typeof invitationSchema>
export type IssuedLink = z.infer<typeof issuedLinkSchema>

/** The caller's family, or `null` when they do not belong to one yet. */
export async function fetchMyFamily(signal?: AbortSignal): Promise<MyFamily | null> {
  try {
    return await apiRequest('/api/v1/family', myFamilySchema, { signal })
  } catch (error) {
    if (error instanceof ApiError && error.status === 404) {
      return null
    }
    throw error
  }
}
