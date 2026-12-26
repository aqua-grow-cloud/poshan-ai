import { z } from 'zod'
import { apiCommand, apiRequest } from '@/services/api/client'
import type { Schemas } from '@/services/api/contract'
import {
  fetchKitchens,
  organisationPath,
  organisationRoleSchema,
  type StaffPermission,
  staffPermissionSchema,
} from '@/services/api/work'

const detailSchema = z.object({
  members: z.array(z.object({ userId: z.string(), displayName: z.string(), role: organisationRoleSchema })),
})

const staffMemberSchema = z.object({
  userId: z.string(),
  name: z.string(),
  email: z.string(),
  permissions: z.array(staffPermissionSchema),
}) satisfies z.ZodType<Schemas['StaffMemberView']>
export type StaffMember = z.infer<typeof staffMemberSchema>

export const teamKey = (organisationId: string) => ['organisation', organisationId, 'team'] as const
export const staffKey = ['staff'] as const

/** The colleagues of an organisation, and the kitchens the caller works in. */
export async function fetchTeam(organisationId: string, signal?: AbortSignal) {
  const [detail, kitchens] = await Promise.all([
    apiRequest(organisationPath(organisationId), detailSchema, { signal }),
    fetchKitchens(organisationId, signal),
  ])
  return { members: detail.members, kitchens }
}

export const confirmHygiene = (organisationId: string) =>
  apiCommand(`${organisationPath(organisationId)}/hygiene-confirmation`, { method: 'POST' })

export const acceptInvitation = (token: string) =>
  apiCommand('/api/v1/organisations/invitations/accept', { method: 'POST', body: { token } })

export const fetchStaff = (signal?: AbortSignal) =>
  apiRequest('/api/v1/operator/permissions', z.array(staffMemberSchema), { signal })

export type PermissionChange = { email: string; permission: StaffPermission }

export const givePermission = (change: PermissionChange) =>
  apiCommand('/api/v1/operator/permissions', { method: 'POST', body: change })

export const removePermission = (change: PermissionChange) =>
  apiCommand('/api/v1/operator/permissions/revoke', { method: 'POST', body: change })
