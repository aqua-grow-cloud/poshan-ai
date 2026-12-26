import { render } from '@testing-library/react'
import { HttpResponse, http } from 'msw'
import { App } from '@/app/App'
import { server } from './server'

export const problem = (status: number, detail: string) =>
  HttpResponse.json({ title: 'Problem', status, detail }, { status, headers: { 'Content-Type': 'application/problem+json' } })

export const alice = {
  loginId: '7f3c1c1e-0000-4000-8000-000000000001',
  email: 'alice@poshan.test',
  displayName: 'Alice Example',
  roles: [] as string[],
  emailVerified: true,
  declarationVersion: '2026-11-v1',
}

/** Opens the app at a path, the way a browser would after following a link. */
export function renderAt(path: string) {
  window.history.pushState({}, '', path)
  return render(<App />)
}

export function signedInAs(session: typeof alice) {
  server.use(http.get('*/api/v1/me', () => HttpResponse.json(session)))
}

export function signedOut() {
  server.use(http.get('*/api/v1/me', () => problem(401, 'Authentication is required.')))
}

/** Says whether this installation is the commercial service. Without it, tests run as the family pilot. */
export function commercialService(commercial: boolean) {
  server.use(http.get('*/api/v1/version', () => HttpResponse.json({ version: 'dev', commit: 'unknown', commercial })))
}
