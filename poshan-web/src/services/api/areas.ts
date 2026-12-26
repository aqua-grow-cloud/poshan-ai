import { z } from 'zod'
import { apiRequest } from './client'

const areaSchema = z.object({ id: z.string(), market: z.string(), name: z.string() })
/** The areas in which partners work; everybody who works here may read them. */
export const areas = {
  queryKey: ['areas'] as const,
  queryFn: ({ signal }: { signal: AbortSignal }) =>
    apiRequest('/api/v1/organisations/areas', z.array(areaSchema), { signal }),
}
