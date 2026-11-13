import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { server } from '@/test/server'
import { redirectTo } from '@/utils/navigation'
import { App } from './App'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

const unauthorized = () =>
  HttpResponse.json(
    { type: 'about:blank', title: 'Unauthorized', status: 401, detail: 'Authentication is required.' },
    { status: 401, headers: { 'Content-Type': 'application/problem+json' } },
  )

const alice = { loginId: '7f3c1c1e-0000-4000-8000-000000000001', email: 'alice@poshan.test', displayName: 'Alice Example', roles: [] }

describe('App', () => {
  // Signed-in people who are not in a family yet: the dashboard asks the API, which answers 404.
  beforeEach(() => {
    server.use(
      http.get('*/api/v1/family', () =>
        HttpResponse.json({ title: 'Not Found', status: 404, detail: 'You are not part of a family.' }, { status: 404 }),
      ),
    )
  })

  it('shows sign-in when there is no session and starts login on click', async () => {
    server.use(http.get('*/api/v1/me', unauthorized))
    render(<App />)

    expect(screen.getByRole('status')).toHaveTextContent('Loading')
    await userEvent.click(await screen.findByRole('button', { name: 'Sign in' }))

    expect(redirectTo).toHaveBeenCalledWith('/oauth2/authorization/keycloak')
    expect(screen.queryByText(/Hello/)).not.toBeInTheDocument()
  })

  it('shows the signed-in user on the dashboard', async () => {
    server.use(http.get('*/api/v1/me', () => HttpResponse.json(alice)))
    render(<App />)

    expect(await screen.findByRole('heading', { name: 'Hello, Alice Example' })).toBeInTheDocument()
    expect(screen.getByText('alice@poshan.test')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Sign in' })).not.toBeInTheDocument()
  })

  it('marks the platform operator', async () => {
    server.use(http.get('*/api/v1/me', () => HttpResponse.json({ ...alice, roles: ['PLATFORM_OPERATOR'] })))
    render(<App />)

    expect(await screen.findByText(/as platform operator/)).toBeInTheDocument()
  })

  it('shows an error with retry when the API fails, and recovers', async () => {
    let calls = 0
    server.use(
      http.get('*/api/v1/me', () => {
        calls += 1
        return calls === 1
          ? HttpResponse.json({ title: 'Internal Server Error', status: 500 }, { status: 500 })
          : HttpResponse.json(alice)
      }),
    )
    render(<App />)

    expect(await screen.findByRole('alert')).toHaveTextContent('We could not reach Poshan AI')
    await userEvent.click(screen.getByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('heading', { name: 'Hello, Alice Example' })).toBeInTheDocument()
  })

  it('treats a malformed session payload as an error, not as signed in', async () => {
    server.use(http.get('*/api/v1/me', () => HttpResponse.json({ email: 'alice@poshan.test' })))
    render(<App />)

    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(screen.queryByText(/Hello/)).not.toBeInTheDocument()
  })

  it('signs out with the CSRF token and follows the logout URL from the API', async () => {
    document.cookie = 'XSRF-TOKEN=csrf-test-token; path=/'
    let csrfHeader: string | null = null
    server.use(
      http.get('*/api/v1/me', () => HttpResponse.json(alice)),
      http.post('*/logout', ({ request }) => {
        csrfHeader = request.headers.get('X-XSRF-TOKEN')
        return HttpResponse.json({ logoutUrl: 'http://localhost:8081/realms/poshan/protocol/openid-connect/logout' })
      }),
    )
    render(<App />)

    await userEvent.click(await screen.findByRole('button', { name: 'Sign out' }))

    await vi.waitFor(() =>
      expect(redirectTo).toHaveBeenCalledWith('http://localhost:8081/realms/poshan/protocol/openid-connect/logout'),
    )
    expect(csrfHeader).toBe('csrf-test-token')
  })

  it('tells the user when sign-out fails', async () => {
    server.use(
      http.get('*/api/v1/me', () => HttpResponse.json(alice)),
      http.post('*/logout', () => HttpResponse.json({ title: 'Forbidden', status: 403 }, { status: 403 })),
    )
    render(<App />)

    await userEvent.click(await screen.findByRole('button', { name: 'Sign out' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Could not sign out')
    expect(redirectTo).not.toHaveBeenCalled()
  })

  it('shows which version is running, signed in or not', async () => {
    server.use(http.get('*/api/v1/me', unauthorized))
    render(<App />)

    await screen.findByRole('button', { name: 'Sign in' })
    // Builds outside the release pipeline report "dev".
    expect(screen.getByRole('contentinfo')).toHaveTextContent('Version dev')
  })
})
