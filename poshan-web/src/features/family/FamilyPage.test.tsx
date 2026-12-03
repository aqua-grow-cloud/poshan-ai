import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'

const admin = { id: 'f1', name: 'Sharma', role: 'FAMILY_ADMIN' }
const members = [
  { userId: 'u1', displayName: 'Priya Sharma', role: 'FAMILY_ADMIN', joinedAt: '2026-11-01T10:00:00Z' },
  { userId: 'u2', displayName: 'Arjun Sharma', role: 'FAMILY_MEMBER', joinedAt: '2026-11-02T10:00:00Z' },
]
const pending = { id: 'i1', role: 'FAMILY_MEMBER', label: 'Meera', state: 'PENDING', expiresAt: '2026-11-20T10:00:00Z' }

describe('family page', () => {
  it('shows an admin the members and the links', async () => {
    signedInAs(alice)
    server.use(
      http.get('*/api/v1/family', () => HttpResponse.json(admin)),
      http.get('*/api/v1/family/members', () => HttpResponse.json(members)),
      http.get('*/api/v1/family/invitations', () => HttpResponse.json([pending])),
    )
    renderAt('/account/family')

    expect(await screen.findByRole('heading', { name: 'Sharma' })).toBeInTheDocument()
    expect(await screen.findByText('Arjun Sharma')).toBeInTheDocument()
    expect(await screen.findByText('Meera')).toBeInTheDocument()
    // Contact details are not part of what the API gives, so nothing to show.
    expect(screen.queryByText(/@/, { selector: 'li *' })).not.toBeInTheDocument()
  })

  it('shows a plain member only a welcome, and asks the API for nothing admin-only', async () => {
    signedInAs(alice)
    const adminCalls = vi.fn()
    server.use(
      http.get('*/api/v1/family', () => HttpResponse.json({ ...admin, role: 'FAMILY_MEMBER' })),
      http.get('*/api/v1/family/members', () => adminCalls()),
      http.get('*/api/v1/family/invitations', () => adminCalls()),
    )
    renderAt('/account/family')

    expect(await screen.findByText('You are a member of this family.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /link/i })).not.toBeInTheDocument()
    expect(adminCalls).not.toHaveBeenCalled()
  })

  it('tells someone with no family to ask for a link', async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/family', () => problem(404, 'You are not part of a family.')))
    renderAt('/account/family')

    expect(await screen.findByText('You are not in a family yet')).toBeInTheDocument()
  })

  it('shows a new link once, with the label, and refreshes the list', async () => {
    signedInAs(alice)
    let created = false
    let sentLabel: string | undefined
    server.use(
      http.get('*/api/v1/family', () => HttpResponse.json(admin)),
      http.get('*/api/v1/family/members', () => HttpResponse.json(members)),
      http.get('*/api/v1/family/invitations', () => HttpResponse.json(created ? [pending] : [])),
      http.post('*/api/v1/family/invitations', async ({ request }) => {
        sentLabel = ((await request.json()) as { label: string }).label
        created = true
        return HttpResponse.json(
          { invitation: pending, joinUrl: 'http://localhost:5173/join/new-secret' },
          { status: 201 },
        )
      }),
    )
    renderAt('/account/family')

    await userEvent.type(await screen.findByLabelText(/Who is this link for/), 'Meera')
    await userEvent.click(screen.getByRole('button', { name: 'New member link' }))

    const notice = await screen.findByRole('status')
    expect(within(notice).getByLabelText('Join link')).toHaveValue('http://localhost:5173/join/new-secret')
    expect(sentLabel).toBe('Meera')
    expect(await screen.findByText('Waiting · valid until', { exact: false })).toBeInTheDocument()

    await userEvent.click(within(notice).getByRole('button', { name: 'Done' }))
    expect(screen.queryByLabelText('Join link')).not.toBeInTheDocument()
  })

  it('gives a fresh link for an old one and cancels one on request', async () => {
    signedInAs(alice)
    const calls: string[] = []
    server.use(
      http.get('*/api/v1/family', () => HttpResponse.json(admin)),
      http.get('*/api/v1/family/members', () => HttpResponse.json(members)),
      http.get('*/api/v1/family/invitations', () => HttpResponse.json([pending])),
      http.post('*/api/v1/family/invitations/i1/renew', () => {
        calls.push('renew')
        return HttpResponse.json({ invitation: pending, joinUrl: 'http://localhost:5173/join/renewed' })
      }),
      http.delete('*/api/v1/family/invitations/i1', () => {
        calls.push('revoke')
        return new HttpResponse(null, { status: 204 })
      }),
    )
    renderAt('/account/family')

    await userEvent.click(await screen.findByRole('button', { name: 'New link' }))
    expect(await screen.findByLabelText('Join link')).toHaveValue('http://localhost:5173/join/renewed')
    await userEvent.click(screen.getByRole('button', { name: 'Cancel' }))

    await vi.waitFor(() => expect(calls).toEqual(['renew', 'revoke']))
  })

  it("removes a member only after the admin confirms and shows the API's refusal", async () => {
    signedInAs(alice)
    server.use(
      http.get('*/api/v1/family', () => HttpResponse.json(admin)),
      http.get('*/api/v1/family/members', () => HttpResponse.json(members)),
      http.get('*/api/v1/family/invitations', () => HttpResponse.json([])),
      http.delete('*/api/v1/family/members/u1', () => problem(409, 'A family needs at least one admin.')),
    )
    const confirm = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true)
    renderAt('/account/family')

    const row = (await screen.findByText('Priya Sharma')).closest('li') as HTMLElement
    await userEvent.click(within(row).getByRole('button', { name: 'Remove' }))
    expect(screen.queryByRole('alert')).not.toBeInTheDocument()
    await userEvent.click(within(row).getByRole('button', { name: 'Remove' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('at least one admin')
    expect(confirm).toHaveBeenCalledTimes(2)
  })

  it('promotes a member and refreshes the list', async () => {
    signedInAs(alice)
    let sent: unknown
    server.use(
      http.get('*/api/v1/family', () => HttpResponse.json(admin)),
      http.get('*/api/v1/family/members', () => HttpResponse.json(members)),
      http.get('*/api/v1/family/invitations', () => HttpResponse.json([])),
      http.put('*/api/v1/family/members/u2/role', async ({ request }) => {
        sent = await request.json()
        return new HttpResponse(null, { status: 204 })
      }),
    )
    renderAt('/family')

    const row = (await screen.findByText('Arjun Sharma')).closest('li') as HTMLElement
    await userEvent.click(within(row).getByRole('button', { name: 'Make admin' }))

    await vi.waitFor(() => expect(sent).toEqual({ role: 'FAMILY_ADMIN' }))
    const admins = (await screen.findByText('Priya Sharma')).closest('li') as HTMLElement
    expect(within(admins).getByRole('button', { name: 'Make member' })).toBeInTheDocument()
  })

  it("shows the API's refusal when the last admin is demoted", async () => {
    signedInAs(alice)
    server.use(
      http.get('*/api/v1/family', () => HttpResponse.json(admin)),
      http.get('*/api/v1/family/members', () => HttpResponse.json(members)),
      http.get('*/api/v1/family/invitations', () => HttpResponse.json([])),
      http.put('*/api/v1/family/members/u1/role', () => problem(409, 'A family needs at least one admin.')),
    )
    renderAt('/family')

    const row = (await screen.findByText('Priya Sharma')).closest('li') as HTMLElement
    await userEvent.click(within(row).getByRole('button', { name: 'Make member' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('at least one admin')
  })

  it('renames the family and shows the new name', async () => {
    signedInAs(alice)
    let sent: unknown
    server.use(
      http.get('*/api/v1/family', () => HttpResponse.json(admin)),
      http.get('*/api/v1/family/members', () => HttpResponse.json(members)),
      http.get('*/api/v1/family/invitations', () => HttpResponse.json([])),
      http.patch('*/api/v1/family', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({ ...admin, name: 'Sharma-Rao' })
      }),
    )
    renderAt('/family')

    await userEvent.click(await screen.findByRole('button', { name: 'Rename family' }))
    const field = screen.getByLabelText('Family name')
    await userEvent.clear(field)
    await userEvent.type(field, 'Sharma-Rao')
    await userEvent.click(screen.getByRole('button', { name: 'Save name' }))

    expect(await screen.findByRole('heading', { name: 'Sharma-Rao' })).toBeInTheDocument()
    expect(sent).toEqual({ name: 'Sharma-Rao' })
  })
})
