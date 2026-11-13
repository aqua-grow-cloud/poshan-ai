import { z } from 'zod'
import type { Schemas } from '@/services/api/contract'
import { apiCommand, apiRequest } from '@/services/api/client'

const previewSchema = z.object({
  status: z.enum(['VALID', 'EXPIRED', 'USED', 'REVOKED', 'UNKNOWN']),
  familyName: z.string().nullish(),
  role: z.enum(['FAMILY_ADMIN', 'FAMILY_MEMBER']).nullish(),
  declarationVersion: z.string().nullish(),
}) satisfies z.ZodType<Schemas['JoinPreviewView']>

export type JoinPreview = z.infer<typeof previewSchema>
export type JoinRequest = Schemas['JoinRequest']

/** What the link is, without using it. The token travels in the body so it never lands in a URL log. */
export const previewJoinLink = (token: string, signal?: AbortSignal) =>
  apiRequest('/api/v1/join/preview', previewSchema, { method: 'POST', body: { token }, signal })

export const join = (request: JoinRequest) => apiCommand('/api/v1/join', { method: 'POST', body: request })
