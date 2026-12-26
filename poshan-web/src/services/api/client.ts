import { z } from 'zod'

/** RFC 9457 problem details, as returned by poshan-api for every error. */
const problemSchema = z.object({
  title: z.string().optional(),
  status: z.number().optional(),
  detail: z.string().optional(),
})

export class ApiError extends Error {
  readonly status: number

  constructor(status: number, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
  }
}

const CSRF_COOKIE = 'XSRF-TOKEN'
const CSRF_HEADER = 'X-XSRF-TOKEN'
const SAFE_METHODS = new Set(['GET', 'HEAD', 'OPTIONS'])

function readCookie(name: string): string | undefined {
  const prefix = `${name}=`
  const entry = document.cookie.split('; ').find((cookie) => cookie.startsWith(prefix))
  return entry ? decodeURIComponent(entry.slice(prefix.length)) : undefined
}

async function toApiError(response: Response): Promise<ApiError> {
  const fallback = 'The request could not be completed.'
  try {
    const problem = problemSchema.safeParse(await response.json())
    return new ApiError(response.status, problem.success ? (problem.data.detail ?? problem.data.title ?? fallback) : fallback)
  } catch {
    return new ApiError(response.status, fallback)
  }
}

type RequestOptions = {
  method?: 'GET' | 'POST' | 'PUT' | 'PATCH' | 'DELETE'
  body?: unknown
  signal?: AbortSignal
  /** Error statuses whose body is part of the normal answer (for example a refused import's report). */
  alsoAccept?: number[]
}

async function send(path: string, options: RequestOptions): Promise<Response> {
  const method = options.method ?? 'GET'
  const headers = new Headers({ Accept: 'application/json' })
  // The browser itself names the type of a form with files, because only it knows the boundary.
  const form = options.body instanceof FormData ? options.body : undefined
  if (options.body !== undefined && !form) {
    headers.set('Content-Type', 'application/json')
  }
  if (!SAFE_METHODS.has(method)) {
    const token = readCookie(CSRF_COOKIE)
    if (token) {
      headers.set(CSRF_HEADER, token)
    }
  }

  const response = await fetch(path, {
    method,
    headers,
    credentials: 'same-origin',
    body: form ?? (options.body === undefined ? undefined : JSON.stringify(options.body)),
    signal: options.signal,
  })

  if (!response.ok && !options.alsoAccept?.includes(response.status)) {
    throw await toApiError(response)
  }
  return response
}

/**
 * The only place the web app talks to the server. Sends the session cookie, adds the CSRF token to
 * state-changing requests, turns error responses into {@link ApiError} and validates the response
 * body against the given schema so the rest of the app can trust its types.
 */
export async function apiRequest<T>(path: string, schema: z.ZodType<T>, options: RequestOptions = {}): Promise<T> {
  const response = await send(path, options)
  const parsed = schema.safeParse(await response.json())
  if (!parsed.success) {
    throw new ApiError(response.status, 'The server sent an unexpected response.')
  }
  return parsed.data
}

/** For calls that answer with no body (201 or 204): only success or failure matters. */
export async function apiCommand(path: string, options: RequestOptions = {}): Promise<void> {
  await send(path, options)
}
