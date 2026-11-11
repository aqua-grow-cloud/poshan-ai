import { z } from 'zod'
import { ApiError, apiRequest } from '@/services/api/client'

const sessionSchema = z.object({
  subject: z.string().min(1),
  email: z.string().nullable(),
  displayName: z.string().nullable(),
  roles: z.array(z.string()),
})

export type Session = z.infer<typeof sessionSchema>

const logoutSchema = z.object({ logoutUrl: z.url() })

export const LOGIN_URL = '/oauth2/authorization/keycloak'

/** The signed-in user, or `null` when there is no session. Other failures are thrown. */
export async function fetchSession(signal?: AbortSignal): Promise<Session | null> {
  try {
    return await apiRequest('/api/v1/me', sessionSchema, { signal })
  } catch (error) {
    if (error instanceof ApiError && error.status === 401) {
      return null
    }
    throw error
  }
}

/** Ends the application session and returns where to send the browser to end the Keycloak session. */
export async function endSession(): Promise<string> {
  const { logoutUrl } = await apiRequest('/logout', logoutSchema, { method: 'POST' })
  return logoutUrl
}
