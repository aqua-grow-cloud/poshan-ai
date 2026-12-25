import { z } from 'zod'
import { apiRequest } from './client'

// An API from before the commercial service does not send the field: it is the family pilot.
const versionSchema = z.object({ commercial: z.boolean().optional() })

export const versionQueryKey = ['version'] as const

/** Whether this installation is the commercial service (ADR 0014) or the family pilot. */
export async function fetchIsCommercial(signal?: AbortSignal): Promise<boolean> {
  const { commercial } = await apiRequest('/api/v1/version', versionSchema, { signal })
  return commercial ?? false
}
