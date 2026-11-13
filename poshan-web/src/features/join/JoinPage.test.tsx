import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { server } from '@/test/server'
import { problem, renderAt, signedOut } from '@/test/render'
import { redirectTo } from '@/utils/navigation'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

const valid = { status: 'VALID', familyName: 'Sharma', role: 'FAMILY_MEMBER', declarationVersion: '2026-11-v1' }

function previewReturns(body: object) {
  server.use(http.post('*/api/v1/join/preview', () => HttpResponse.json(body)))
}

async function fillForm(overrides: { password?: string; confirm?: string; declare?: boolean } = {}) {
  await userEvent.type(await screen.findByLabelText('First name'), 'Priya')
  await userEvent.type(screen.getByLabelText('Last name'), 'Sharma')
  await userEvent.type(screen.getByLabelText('Email'), 'priya@example.com')
  await userEvent.type(screen.getByLabelText('Password'), overrides.password ?? 'long-enough-1')
  await userEvent.type(screen.getByLabelText('Confirm password'), overrides.confirm ?? overrides.password ?? 'long-enough-1')
  if (overrides.declare !== false) {
    await userEvent.click(screen.getByRole('checkbox'))
  }
}

describe('join page', () => {
  it('works without signing in and names the family', async () => {
    signedOut()
    previewReturns(valid)
    renderAt('/join/some-secret')

    expect(await screen.findByRole('heading', { name: 'Join the Sharma family' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Sign in' })).not.toBeInTheDocument()
  })

  it.each([
    ['EXPIRED', 'This link has expired'],
    ['USED', 'This link has already been used'],
    ['REVOKED', 'This link was cancelled'],
    ['UNKNOWN', 'This link is not valid'],
  ])('says so plainly for a %s link and shows no form', async (status, title) => {
    signedOut()
    previewReturns({ status })
    renderAt('/join/some-secret')

    expect(await screen.findByText(title)).toBeInTheDocument()
    expect(screen.queryByLabelText('Password')).not.toBeInTheDocument()
  })

  it('sends the link secret in the body, never in a URL, and offers sign-in afterwards', async () => {
    signedOut()
    previewReturns(valid)
    let body: Record<string, string> = {}
    let url = ''
    server.use(
      http.post('*/api/v1/join', async ({ request }) => {
        url = request.url
        body = (await request.json()) as Record<string, string>
        return new HttpResponse(null, { status: 201 })
      }),
    )
    renderAt('/join/some-secret')

    await fillForm()
    await userEvent.click(screen.getByRole('button', { name: 'Create my account' }))

    expect(await screen.findByText('Your account is ready')).toBeInTheDocument()
    expect(body).toEqual({
      token: 'some-secret',
      firstName: 'Priya',
      lastName: 'Sharma',
      email: 'priya@example.com',
      password: 'long-enough-1',
      declarationVersion: '2026-11-v1',
    })
    expect(url).not.toContain('some-secret')
    await userEvent.click(screen.getByRole('button', { name: 'Sign in' }))
    expect(redirectTo).toHaveBeenCalledWith('/oauth2/authorization/keycloak')
  })

  it('checks the form before sending anything', async () => {
    signedOut()
    previewReturns(valid)
    let sent = false
    server.use(
      http.post('*/api/v1/join', () => {
        sent = true
        return new HttpResponse(null, { status: 201 })
      }),
    )
    renderAt('/join/some-secret')

    await fillForm({ password: 'short', confirm: 'different', declare: false })
    await userEvent.click(screen.getByRole('button', { name: 'Create my account' }))

    expect(await screen.findByText('Use at least 8 characters.')).toBeInTheDocument()
    expect(screen.getByText('The two passwords are not the same.')).toBeInTheDocument()
    expect(screen.getByText('Please confirm this to continue.')).toBeInTheDocument()
    expect(sent).toBe(false)
  })

  it("shows the server's reason when the email is taken and keeps what was typed", async () => {
    signedOut()
    previewReturns(valid)
    server.use(
      http.post('*/api/v1/join', () => problem(409, 'An account with this email already exists. Sign in instead.')),
    )
    renderAt('/join/some-secret')

    await fillForm()
    await userEvent.click(screen.getByRole('button', { name: 'Create my account' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('already exists')
    expect(screen.getByLabelText('Email')).toHaveValue('priya@example.com')
  })

  it('will not collect consent to wording it cannot show', async () => {
    signedOut()
    previewReturns({ ...valid, declarationVersion: '2099-01-v9' })
    renderAt('/join/some-secret')

    expect(await screen.findByRole('alert')).toHaveTextContent('Please reload this page')
    expect(screen.queryByLabelText('Password')).not.toBeInTheDocument()
  })

  it('offers a retry when the link cannot be checked', async () => {
    signedOut()
    let calls = 0
    server.use(
      http.post('*/api/v1/join/preview', () => {
        calls += 1
        return calls === 1 ? problem(500, 'boom') : HttpResponse.json(valid)
      }),
    )
    renderAt('/join/some-secret')

    await userEvent.click(await screen.findByRole('button', { name: 'Try again' }))

    expect(await screen.findByRole('heading', { name: 'Join the Sharma family' })).toBeInTheDocument()
  })
})
