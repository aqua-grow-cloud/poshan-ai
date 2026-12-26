import { z } from 'zod'
import { apiRequest } from './client'

// An API from before the commercial service does not send the fields: it is the family pilot.
const versionSchema = z.object({ commercial: z.boolean().default(false), beta: z.boolean().default(false) })

/** Which installation this is (ADR 0014). It cannot change while the page is open. */
export const installation = {
  queryKey: ['version'] as const,
  queryFn: ({ signal }: { signal: AbortSignal }) => apiRequest('/api/v1/version', versionSchema, { signal }),
  staleTime: Number.POSITIVE_INFINITY,
}
