import { z } from 'zod'
import { ApiError, apiRequest } from '@/services/api/client'

const sessionSchema = z.object({
  loginId: z.string().min(1),
  email: z.string().nullable(),
  displayName: z.string().nullable(),
  roles: z.array(z.string()),
  noAllergyDeclaredAt: z.string().nullish(),
  declarationVersion: z.string().optional(),
  /** Only the commercial service sends the mail that confirms an address. */
  emailVerified: z.boolean().optional(),
})

export type Session = z.infer<typeof sessionSchema>

const logoutSchema = z.object({ logoutUrl: z.url() })

export const sessionQueryKey = ['session'] as const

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

/** Changes the signed-in person's own name. Returns the refreshed session. */
export const renameAccount = (name: { firstName: string; lastName: string }): Promise<Session> =>
  apiRequest('/api/v1/me', sessionSchema, { method: 'PATCH', body: name })
