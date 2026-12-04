import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { describe, expect, it, vi } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'

const operator = { ...alice, roles: ['PLATFORM_OPERATOR'] }
const summary = { id: 'f1', name: 'Sharma', createdAt: '2026-11-01T10:00:00Z', memberCount: 2, pendingInvitationCount: 1 }
const detail = {
  family: { id: 'f1', name: 'Sharma', description: null },
  members: [{ userId: 'u1', displayName: 'Priya Sharma', role: 'FAMILY_ADMIN', joinedAt: '2026-11-01T10:00:00Z' }],
  invitations: [
    { id: 'i1', role: 'FAMILY_ADMIN', label: 'Priya', state: 'ACCEPTED', expiresAt: '2026-11-08T10:00:00Z' },
    { id: 'i2', role: 'FAMILY_MEMBER', label: 'Not for the operator', state: 'PENDING', expiresAt: '2026-11-08T10:00:00Z' },
  ],
}

describe('operator pages', () => {
  it('sends the operator from the dashboard to the families', async () => {
    signedInAs(operator)
    server.use(http.get('*/api/v1/operator/families', () => HttpResponse.json([summary])))
    renderAt('/')

    await userEvent.click(await screen.findByRole('link', { name: /Families/ }))

    expect(await screen.findByText('Sharma')).toBeInTheDocument()
    expect(screen.getByText('2 members · 1 links waiting')).toBeInTheDocument()
  })

  it('creates a family and lands on its page, ready to make the admin a link', async () => {
    signedInAs(operator)
    let listed = false
    server.use(
      http.get('*/api/v1/operator/families', () => HttpResponse.json(listed ? [summary] : [])),
      http.post('*/api/v1/operator/families', async ({ request }) => {
        expect(await request.json()).toEqual({ name: 'Sharma' })
        listed = true
        return HttpResponse.json(detail.family, { status: 201 })
      }),
      http.get('*/api/v1/operator/families/f1', () => HttpResponse.json({ ...detail, invitations: [], members: [] })),
    )
    renderAt('/operator')

    await userEvent.type(await screen.findByLabelText('New family name'), 'Sharma')
    await userEvent.click(screen.getByRole('button', { name: 'Create family' }))

    expect(await screen.findByRole('heading', { name: 'Sharma' })).toBeInTheDocument()
    expect(await screen.findByRole('button', { name: 'New family admin link' })).toBeInTheDocument()
  })

  it('shows only the admin links on a family page, and makes one', async () => {
    signedInAs(operator)
    server.use(
      http.get('*/api/v1/operator/families/f1', () => HttpResponse.json(detail)),
      http.post('*/api/v1/operator/families/f1/invitations', () =>
        HttpResponse.json(
          { invitation: detail.invitations[0], joinUrl: 'http://localhost:5173/join/admin-secret' },
          { status: 201 },
        ),
      ),
    )
    renderAt('/operator/families/f1')

    expect(await screen.findByText('Priya Sharma')).toBeInTheDocument()
    expect(screen.queryByText('Not for the operator')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'New family admin link' }))

    expect(await screen.findByLabelText('Join link')).toHaveValue('http://localhost:5173/join/admin-secret')
  })

  it('removes a member after the operator confirms, and shows the API refusal for the last admin', async () => {
    signedInAs(operator)
    let removed = 0
    server.use(
      http.get('*/api/v1/operator/families/f1', () => HttpResponse.json(detail)),
      http.delete('*/api/v1/operator/families/f1/members/u1', () => {
        removed += 1
        return problem(409, 'A family needs at least one admin.')
      }),
    )
    const confirm = vi.spyOn(window, 'confirm').mockReturnValueOnce(false).mockReturnValueOnce(true)
    renderAt('/operator/families/f1')

    const row = (await screen.findByText('Priya Sharma')).closest('li') as HTMLElement
    await userEvent.click(within(row).getByRole('button', { name: 'Remove' }))
    expect(removed).toBe(0)
    await userEvent.click(within(row).getByRole('button', { name: 'Remove' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('at least one admin')
    expect(removed).toBe(1)
    expect(confirm).toHaveBeenCalledTimes(2)
  })

  it("shows the API's refusal to someone who is not the operator", async () => {
    signedInAs(alice)
    server.use(http.get('*/api/v1/operator/families/f1', () => problem(403, 'Only the platform operator can do this.')))
    renderAt('/operator/families/f1')

    expect(await screen.findByRole('alert')).toHaveTextContent('Only the platform operator')
  })
})
