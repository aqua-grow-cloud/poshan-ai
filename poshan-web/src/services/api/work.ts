import { z } from 'zod'
import { apiRequest } from './client'
import type { Schemas } from './contract'

export const STAFF_PERMISSIONS = [
  'OPERATIONS',
  'CONTENT_REVIEW',
  'FINANCE',
  'SUPPORT',
  'CONFIGURATION',
  'RECALL',
  'AUDIT',
] as const satisfies readonly Schemas['StaffMemberView']['permissions'][number][]
export const staffPermissionSchema = z.enum(STAFF_PERMISSIONS)
export type StaffPermission = z.infer<typeof staffPermissionSchema>

export const organisationTypeSchema = z.enum(['NUTRITIONIST', 'KITCHEN', 'DELIVERY'])
export const organisationRoleSchema = z.enum(['OWNER', 'STAFF'])

const myOrganisationSchema = z.object({
  id: z.string(),
  market: z.string(),
  type: organisationTypeSchema,
  name: z.string(),
  role: organisationRoleSchema,
  mayAcceptWork: z.boolean(),
  hygieneConfirmed: z.boolean(),
}) satisfies z.ZodType<Schemas['MyOrganisationView']>
export type MyOrganisation = z.infer<typeof myOrganisationSchema>

const kitchenSchema = z.object({
  id: z.string(),
  name: z.string(),
  street: z.string(),
  houseNumber: z.string(),
  postcode: z.string(),
  city: z.string(),
})
export type Kitchen = z.infer<typeof kitchenSchema>

export const organisationPath = (id: string) => `/api/v1/organisations/${encodeURIComponent(id)}`
export const kitchensKey = (organisationId: string) => ['organisation', organisationId, 'kitchens'] as const
/** The kitchens of the organisation that the caller works in. */
export const fetchKitchens = (organisationId: string, signal?: AbortSignal) =>
  apiRequest(`${organisationPath(organisationId)}/kitchens`, z.array(kitchenSchema), { signal })

/** Where somebody works, and what they may do for the platform itself. Empty for a customer. */
export type Work = { organisations: MyOrganisation[]; permissions: StaffPermission[] }

export async function fetchWork(signal?: AbortSignal): Promise<Work> {
  const [organisations, permissions] = await Promise.all([
    apiRequest('/api/v1/organisations', z.array(myOrganisationSchema), { signal }),
    apiRequest('/api/v1/me/permissions', z.array(staffPermissionSchema), { signal }),
  ])
  return { organisations, permissions }
}
