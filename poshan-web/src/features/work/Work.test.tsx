import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Schemas } from '@/services/api/contract'
import { answers, customerHas } from '@/test/customer'
import { alice, commercialService, problem, renderAt, signedInAs, signedOut } from '@/test/render'
import { server } from '@/test/server'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

type Organisation = Schemas['MyOrganisationView']
const kitchen: Organisation = {
  id: 'o1',
  type: 'KITCHEN',
  name: 'Curry Leaf Kitchens',
  role: 'STAFF',
  mayAcceptWork: false,
  hygieneConfirmed: true,
}
const courier: Organisation = { ...kitchen, id: 'o2', type: 'DELIVERY', name: 'City Bikes', role: 'OWNER', mayAcceptWork: true }
const operator = { ...alice, roles: ['PLATFORM_OPERATOR'] }

/** An organisation with one kitchen and two people. */
function worksFor(...organisations: Organisation[]) {
  answers('/organisations', organisations)
  for (const { id, type, name } of organisations) {
    answers(`/organisations/${id}`, {
      organisation: { id, type, name, createdAt: '2026-12-01T10:00:00Z' },
      members: [
        { userId: 'u1', displayName: 'Alice Example', role: 'STAFF', joinedAt: '2026-12-01T10:00:00Z' },
        { userId: 'u2', displayName: 'Bob Example', role: 'OWNER', joinedAt: '2026-12-01T10:00:00Z' },
      ],
    })
    answers(`/organisations/${id}/kitchens`, type === 'KITCHEN' ? [kitchenView] : [])
  }
}

const kitchenView: Schemas['KitchenView'] = {
  id: 'k1',
  organisationId: 'o1',
  name: 'West',
  street: 'Herdweg',
  houseNumber: '1',
  postcode: '70173',
  city: 'Stuttgart',
  phone: '+49 711 1234567',
  facilities: '',
  areaId: 'a1',
  allergens: [],
}

/** Remembers what was sent to an address and answers without a body. */
function recorded(method: 'post' | 'put', path: string) {
  const sent: unknown[] = []
  server.use(
    http[method](`*/api/v1${path}`, async ({ request }) => {
      const body = await request.text()
      sent.push(body ? JSON.parse(body) : null)
      return new HttpResponse(null, { status: 204 })
    }),
  )
  return sent
}

beforeEach(() => {
  sessionStorage.clear()
  localStorage.clear()
  commercialService(true)
  signedInAs(alice)
  answers('/me/subscriptions', [])
})

describe('the start page', () => {
  it('takes staff to the staff area', async () => {
    answers('/me/permissions', ['FINANCE'])
    renderAt('/')

    expect(await screen.findByRole('heading', { level: 1, name: 'Platform staff' })).toBeInTheDocument()
    expect(screen.getByText('Finance')).toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Staff permissions' })).not.toBeInTheDocument()
  })

  it('takes the operator there too, even before the email address is confirmed', async () => {
    signedInAs({ ...operator, emailVerified: false })
    renderAt('/')

    expect(await screen.findByRole('heading', { level: 1, name: 'Platform staff' })).toBeInTheDocument()
    expect(screen.getByText(/You have no permissions yet/)).toBeInTheDocument()
    expect(screen.getAllByRole('link', { name: 'Staff permissions' })[0]).toHaveAttribute('href', '/staff/permissions')
  })

  it('takes a colleague straight to the only place they work', async () => {
    worksFor(kitchen)
    renderAt('/')

    expect(await screen.findByRole('heading', { level: 1, name: 'Curry Leaf Kitchens' })).toBeInTheDocument()
  })

  it('lets somebody with several places choose, and also order as a customer', async () => {
    worksFor(kitchen, courier)
    renderAt('/')

    const areas = await screen.findByRole('list', { name: 'Your areas' })
    expect(within(areas).getAllByRole('link').map((link) => link.getAttribute('href'))).toEqual([
      '/work/o1',
      '/work/o2',
      '/week',
    ])
    expect(within(areas).getByText('Delivery company · Owner')).toBeInTheDocument()
  })

  it('continues with a plan somebody chose, also for a colleague', async () => {
    localStorage.setItem('poshan.chosen-plan', 'p1')
    worksFor(kitchen)
    customerHas()
    renderAt('/')

    expect(await screen.findByRole('heading', { name: 'Getting started' })).toBeInTheDocument()
  })

  it('says so when it cannot find out where somebody works', async () => {
    server.use(http.get('*/api/v1/organisations', () => problem(500, 'Broken')))
    renderAt('/')

    expect(await screen.findByRole('alert', {}, { timeout: 4000 })).toHaveTextContent('We could not reach Poshan AI')
  })
})

describe('the page of an organisation', () => {
  it('shows the kitchens, the colleagues and what I may do', async () => {
    worksFor(kitchen)
    renderAt('/work/o1')

    expect(await screen.findByText('Herdweg 1, 70173 Stuttgart')).toBeInTheDocument()
    expect(screen.getByText('Bob Example')).toBeInTheDocument()
    expect(screen.getByText('No, an owner or a colleague does this')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Confirm' })).not.toBeInTheDocument()
  })

  it('asks for the hygiene confirmation before anybody handles food', async () => {
    worksFor({ ...kitchen, hygieneConfirmed: false })
    const sent = recorded('post', '/organisations/o1/hygiene-confirmation')
    renderAt('/work/o1')

    const confirm = await screen.findByRole('button', { name: 'Confirm' })
    expect(confirm).toBeDisabled()
    await userEvent.click(screen.getByRole('checkbox', { name: /hygiene instruction is valid/ }))
    worksFor(kitchen)
    await userEvent.click(confirm)

    await waitFor(() => expect(screen.queryByRole('button', { name: 'Confirm' })).not.toBeInTheDocument())
    expect(sent).toHaveLength(1)
  })

  it('does not ask a courier for it', async () => {
    worksFor({ ...courier, hygieneConfirmed: false })
    renderAt('/work/o2')

    expect(await screen.findByText('Bob Example')).toBeInTheDocument()
    expect(screen.queryByRole('checkbox')).not.toBeInTheDocument()
  })

  it('does not exist for somebody who does not work there', async () => {
    renderAt('/work/o9')

    expect(await screen.findByRole('alert')).toHaveTextContent('You do not work here')
  })
})

describe('staff permissions', () => {
  const staff: Schemas['StaffMemberView'][] = [
    { userId: 'u2', name: 'Bob Example', email: 'bob@poshan.test', permissions: ['FINANCE', 'AUDIT'] },
  ]

  beforeEach(() => signedInAs(operator))

  it('gives a permission to somebody', async () => {
    answers('/operator/permissions', [])
    const sent = recorded('post', '/operator/permissions')
    renderAt('/staff/permissions')

    expect(await screen.findByText('Nobody has a permission yet.')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('Email'), ' bob@poshan.test ')
    await userEvent.selectOptions(screen.getByLabelText('Permission'), 'Finance')
    answers('/operator/permissions', staff)
    await userEvent.click(screen.getByRole('button', { name: 'Give permission' }))

    expect(await screen.findByText('bob@poshan.test')).toBeInTheDocument()
    expect(sent).toEqual([{ email: 'bob@poshan.test', permission: 'FINANCE' }])
    expect(screen.getByLabelText('Email')).toHaveValue('')
  })

  it('takes one away', async () => {
    answers('/operator/permissions', staff)
    const sent = recorded('post', '/operator/permissions/revoke')
    renderAt('/staff/permissions')

    await userEvent.click(await screen.findByRole('button', { name: 'Remove Audit from Bob Example' }))

    await waitFor(() => expect(sent).toEqual([{ email: 'bob@poshan.test', permission: 'AUDIT' }]))
  })

  it('shows why the server refused, and keeps what was typed', async () => {
    answers('/operator/permissions', [])
    server.use(http.post('*/api/v1/operator/permissions', () => problem(400, 'No account with this confirmed email exists.')))
    renderAt('/staff/permissions')

    await userEvent.type(await screen.findByLabelText('Email'), 'x@poshan.test')
    await userEvent.click(screen.getByRole('button', { name: 'Give permission' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('No account with this confirmed email exists.')
    expect(screen.getByLabelText('Email')).toHaveValue('x@poshan.test')
  })
})

it('shows no staff area to somebody without permissions', async () => {
  renderAt('/staff')

  expect(await screen.findByRole('alert')).toHaveTextContent('You are not platform staff')
})

describe('an invitation', () => {
  it('waits while somebody signs in, and leaves the address bar', async () => {
    signedOut()
    renderAt('/organisation-invitation#secret')

    expect(await screen.findByRole('heading', { name: 'You are invited to join a team' })).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Create an account' })).toHaveAttribute('href', '/sign-up')
    expect(window.location.hash).toBe('')
  })

  it('is offered after signing in and accepted only by a click', async () => {
    sessionStorage.setItem('poshan.invitation', 'secret')
    const sent = recorded('post', '/organisations/invitations/accept')
    renderAt('/')

    const accept = await screen.findByRole('button', { name: 'Join the team' })
    expect(screen.getByText(/alice@poshan.test/)).toBeInTheDocument()
    expect(sent).toEqual([])
    await waitFor(() => expect(sessionStorage).toHaveLength(0))
    worksFor(kitchen)
    await userEvent.click(accept)

    expect(await screen.findByRole('heading', { level: 1, name: 'Curry Leaf Kitchens' })).toBeInTheDocument()
    expect(sent).toEqual([{ token: 'secret' }])
  })

  it('explains what to do when it was meant for another account', async () => {
    server.use(
      http.post('*/api/v1/organisations/invitations/accept', () =>
        problem(404, 'This invitation is not valid for your account. Ask for a new one.'),
      ),
    )
    renderAt('/organisation-invitation#secret')
    await userEvent.click(await screen.findByRole('button', { name: 'Join the team' }))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('not valid for your account')
    expect(alert).toHaveTextContent('open the link in the email again')
  })

  it('without its secret asks to open the link again', async () => {
    renderAt('/organisation-invitation')

    expect(await screen.findByRole('alert')).toHaveTextContent('open the link in the email again')
  })
})

it('links from the customer account to the work areas, only for people who have some', async () => {
  customerHas()
  worksFor(kitchen)
  renderAt('/account')

  expect(await screen.findByRole('link', { name: 'Go to my work' })).toHaveAttribute('href', '/work')
})

it.each(['/work', '/staff', '/staff/permissions', '/organisation-invitation'])('does not exist in the family pilot: %s', async (path) => {
  commercialService(false)
  renderAt(path)

  expect(await screen.findByText(/not found/i)).toBeInTheDocument()
})
