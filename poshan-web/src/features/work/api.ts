import { z } from 'zod'
import { apiCommand, apiRequest } from '@/services/api/client'
import type { Schemas } from '@/services/api/contract'
import { organisationRoleSchema, type StaffPermission, staffPermissionSchema } from '@/services/api/work'

const kitchenSchema = z.object({
  id: z.string(),
  name: z.string(),
  street: z.string(),
  houseNumber: z.string(),
  postcode: z.string(),
  city: z.string(),
})
export type Kitchen = z.infer<typeof kitchenSchema>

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
  const path = `/api/v1/organisations/${encodeURIComponent(organisationId)}`
  const [detail, kitchens] = await Promise.all([
    apiRequest(path, detailSchema, { signal }),
    apiRequest(`${path}/kitchens`, z.array(kitchenSchema), { signal }),
  ])
  return { members: detail.members, kitchens }
}

export const confirmHygiene = (organisationId: string) =>
  apiCommand(`/api/v1/organisations/${encodeURIComponent(organisationId)}/hygiene-confirmation`, { method: 'POST' })

export const acceptInvitation = (token: string) =>
  apiCommand('/api/v1/organisations/invitations/accept', { method: 'POST', body: { token } })

export const fetchStaff = (signal?: AbortSignal) =>
  apiRequest('/api/v1/operator/permissions', z.array(staffMemberSchema), { signal })

export type PermissionChange = { email: string; permission: StaffPermission }

export const givePermission = (change: PermissionChange) =>
  apiCommand('/api/v1/operator/permissions', { method: 'POST', body: change })

export const removePermission = (change: PermissionChange) =>
  apiCommand('/api/v1/operator/permissions/revoke', { method: 'POST', body: change })
