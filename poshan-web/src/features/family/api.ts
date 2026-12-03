import { z } from 'zod'
import { apiCommand, apiRequest } from '@/services/api/client'
import { invitationSchema, type IssuedLink, issuedLinkSchema, memberSchema, myFamilySchema } from '@/services/api/families'

export const fetchMembers = (signal?: AbortSignal) => apiRequest('/api/v1/family/members', z.array(memberSchema), { signal })

export const removeMember = (userId: string) => apiCommand(`/api/v1/family/members/${userId}`, { method: 'DELETE' })

export const changeMemberRole = ({ userId, role }: { userId: string; role: 'FAMILY_ADMIN' | 'FAMILY_MEMBER' }) =>
  apiCommand(`/api/v1/family/members/${userId}/role`, { method: 'PUT', body: { role } })

export const renameFamily = (name: string) =>
  apiRequest('/api/v1/family', myFamilySchema, { method: 'PATCH', body: { name } })

export const fetchInvitations = (signal?: AbortSignal) =>
  apiRequest('/api/v1/family/invitations', z.array(invitationSchema), { signal })

export const createInvitation = (label: string): Promise<IssuedLink> =>
  apiRequest('/api/v1/family/invitations', issuedLinkSchema, { method: 'POST', body: { label } })

export const renewInvitation = (invitationId: string): Promise<IssuedLink> =>
  apiRequest(`/api/v1/family/invitations/${invitationId}/renew`, issuedLinkSchema, { method: 'POST' })

export const revokeInvitation = (invitationId: string) =>
  apiCommand(`/api/v1/family/invitations/${invitationId}`, { method: 'DELETE' })
