import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Schemas } from '@/services/api/contract'
import { answers } from '@/test/customer'
import { alice, commercialService, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'
import { courier, kitchen, kitchenOwner, kitchenView, recorded, worksFor } from '@/test/work'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

type Verification = Schemas['VerificationView']
const application: Verification = {
  id: 'v1',
  organisationId: 'o2',
  organisationName: 'City Bikes',
  market: 'DE',
  type: 'DELIVERY',
  kitchenId: null,
  kitchenName: null,
  status: 'DRAFT',
  reason: null,
  decidedAt: null,
  legalName: null,
  taxNumber: null,
  accountEnding: null,
  bankCode: null,
  publicTitle: null,
  qualification: null,
  issuer: null,
  vehicle: null,
  insulatedTransport: false,
  documents: [],
  missingDocuments: ['IDENTITY', 'INSURANCE'],
}
const paper: Schemas['DocumentView'] = {
  id: 'd1',
  type: 'INSURANCE',
  fileName: 'policy.pdf',
  issuedOn: '2026-01-01',
  expiresOn: '2027-06-30',
  result: null,
  validUntil: null,
}
const filled: Verification = {
  ...application,
  legalName: 'City Bikes GmbH',
  taxNumber: '99/123/45678',
  accountEnding: '3000',
  vehicle: 'BICYCLE',
  documents: [paper],
}

beforeEach(() => {
  localStorage.clear()
  sessionStorage.clear()
  commercialService(true)
  signedInAs(alice)
  answers('/registration/terms', { customerTermsVersion: 'x', partnerTermsVersion: '2026-12-draft1' })
})

describe('applying as a partner', () => {
  it('creates the organisation and goes on with its approval', async () => {
    const sent = recorded('post', '/organisations', { id: 'o2', type: 'DELIVERY', name: 'City Bikes', createdAt: '2026-12-01T10:00:00Z' })
    answers('/organisations/o2/verifications', [application])
    renderAt('/partner/apply')

    await userEvent.click(await screen.findByRole('radio', { name: /Delivery company/ }))
    await userEvent.type(screen.getByLabelText('Name of the organisation'), ' City Bikes ')
    expect(screen.getByRole('button', { name: 'Apply' })).toBeDisabled()
    await userEvent.selectOptions(screen.getByLabelText('Country'), 'Germany')
    worksFor(courier)
    await userEvent.click(screen.getByRole('button', { name: 'Apply' }))

    expect(await screen.findByRole('heading', { level: 1, name: 'Approval' })).toBeInTheDocument()
    expect(sent).toEqual([{ market: 'DE', type: 'DELIVERY', name: 'City Bikes' }])
  })

  it('is not part of the family pilot', async () => {
    commercialService(false)
    renderAt('/partner/apply')
    expect(await screen.findByText(/not found/i)).toBeInTheDocument()
  })
})

describe('the approval page', () => {
  it('asks a delivery company for its details and shows what is missing', async () => {
    worksFor(courier)
    answers('/organisations/o2/verifications', [application])
    const sent = recorded('put', '/verifications/v1/details', filled)
    renderAt('/work/o2/approval')

    expect(await screen.findByText('Not sent yet')).toBeInTheDocument()
    const missing = screen.getByRole('list', { name: 'Still missing' })
    expect(within(missing).getAllByRole('listitem').map((item) => item.textContent)).toEqual([
      'Proof of identity',
      'Liability insurance',
    ])
    expect(screen.queryByLabelText('Professional title')).not.toBeInTheDocument()

    await userEvent.type(screen.getByLabelText('Legal name'), 'City Bikes GmbH')
    await userEvent.type(screen.getByLabelText('Tax number'), '99/123/45678')
    await userEvent.type(screen.getByLabelText('IBAN'), 'DE89370400440532013000')
    await userEvent.selectOptions(screen.getByLabelText('Vehicle'), 'Bicycle')
    await userEvent.click(screen.getByLabelText('We transport food in insulated boxes.'))
    await userEvent.click(screen.getByRole('button', { name: 'Save details' }))

    await waitFor(() =>
      expect(sent).toEqual([
        {
          legalName: 'City Bikes GmbH',
          taxNumber: '99/123/45678',
          salesTaxNumber: null,
          iban: 'DE89370400440532013000',
          accountNumber: null,
          bankCode: null,
          foodLicence: null,
          publicTitle: null,
          qualification: null,
          issuer: null,
          vehicle: 'BICYCLE',
          insulatedTransport: true,
        },
      ]),
    )
  })

  it('asks an Indian partner for the account number, twice, and the IFSC', async () => {
    worksFor({ ...courier, market: 'IN' })
    answers('/organisations/o2/verifications', [{ ...application, market: 'IN', legalName: 'City Bikes', taxNumber: '1' }])
    const sent = recorded('put', '/verifications/v1/details', filled)
    renderAt('/work/o2/approval')

    await userEvent.type(await screen.findByLabelText('Account number'), '001234567890')
    await userEvent.type(screen.getByLabelText('Account number again'), '001234567809')
    await userEvent.type(screen.getByLabelText('IFSC'), 'SBIN0001234')
    expect(screen.queryByLabelText('IBAN')).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Save details' }))
    expect(screen.getByText('The two account numbers are not the same.')).toBeInTheDocument()
    expect(sent).toEqual([])

    await userEvent.clear(screen.getByLabelText('Account number again'))
    await userEvent.type(screen.getByLabelText('Account number again'), '001234567890')
    await userEvent.click(screen.getByRole('button', { name: 'Save details' }))
    await waitFor(() =>
      expect(sent).toEqual([
        expect.objectContaining({ iban: null, accountNumber: '001234567890', bankCode: 'SBIN0001234' }),
      ]),
    )
  })

  it('asks an Indian kitchen for the number of its food licence', async () => {
    worksFor({ ...kitchenOwner, market: 'IN' })
    const west: Verification = { ...application, organisationId: 'o1', type: 'KITCHEN', kitchenName: 'West', market: 'IN', vehicle: null }
    answers('/organisations/o1/verifications', [west])
    const sent = recorded('put', '/verifications/v1/details', west)
    renderAt('/work/o1/approval')

    const number = await screen.findByLabelText('FSSAI licence number')
    expect(screen.getByText('14 digits')).toBeInTheDocument()
    await userEvent.type(number, '10012345000123')
    await userEvent.type(screen.getByLabelText('Legal name'), 'West Kitchens')
    await userEvent.type(screen.getByLabelText('PAN'), 'AAPFU0939F')
    expect(screen.getByLabelText('GSTIN')).not.toBeRequired()
    await userEvent.type(screen.getByLabelText('GSTIN'), '36AAPFU0939F1ZV')
    await userEvent.type(screen.getByLabelText('Account number'), '001234567890')
    await userEvent.type(screen.getByLabelText('Account number again'), '001234567890')
    await userEvent.type(screen.getByLabelText('IFSC'), 'SBIN0001234')
    await userEvent.click(screen.getByRole('button', { name: 'Save details' }))
    await waitFor(() => expect(sent).toEqual([
        expect.objectContaining({
          foodLicence: '10012345000123',
          taxNumber: 'AAPFU0939F',
          salesTaxNumber: '36AAPFU0939F1ZV',
        }),
      ]))
  })

  it('shows a saved Indian account by its last digits and its IFSC', async () => {
    worksFor({ ...courier, market: 'IN' })
    answers('/organisations/o2/verifications', [
      { ...filled, market: 'IN', status: 'SUBMITTED', accountEnding: '7890', bankCode: 'SBIN0001234' },
    ])
    renderAt('/work/o2/approval')

    expect(await screen.findByText('•••• 7890')).toBeInTheDocument()
    expect(screen.getByText('SBIN0001234')).toBeInTheDocument()
  })

  it('uploads a document with its dates', async () => {
    worksFor(courier)
    answers('/organisations/o2/verifications', [filled])
    let address = ''
    server.use(
      http.post('*/api/v1/verifications/v1/documents', ({ request }) => {
        address = request.url
        return problem(400, 'Only PDF, JPEG and PNG files are accepted.')
      }),
    )
    renderAt('/work/o2/approval')

    await userEvent.selectOptions(await screen.findByLabelText('Kind of document'), 'Proof of identity')
    await userEvent.type(screen.getByLabelText('Issued on'), '2026-02-01')
    await userEvent.upload(screen.getByLabelText('File'), new File(['x'], 'id.pdf', { type: 'application/pdf' }))
    await userEvent.click(screen.getByRole('button', { name: 'Upload' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Only PDF, JPEG and PNG files are accepted.')
    expect(address).toContain('type=IDENTITY&issuedOn=2026-02-01')
    expect(address).not.toContain('expiresOn')
    expect(screen.getByRole('link', { name: 'policy.pdf' })).toHaveAttribute(
      'href',
      '/api/v1/verifications/v1/documents/d1',
    )
  })

  it('sends the application only after the terms were accepted', async () => {
    worksFor(courier)
    answers('/organisations/o2/verifications', [{ ...filled, status: 'MORE_NEEDED', reason: 'The scan is unreadable.' }])
    const sent = recorded('post', '/verifications/v1/submit', { ...filled, status: 'SUBMITTED' })
    renderAt('/work/o2/approval')

    expect(await screen.findByText('The scan is unreadable.')).toBeInTheDocument()
    const send = await screen.findByRole('button', { name: 'Send for approval' })
    expect(send).toBeDisabled()
    await userEvent.click(await screen.findByLabelText('I accept the partner terms.'))
    await userEvent.click(send)

    await waitFor(() => expect(sent).toEqual([{ termsVersion: '2026-12-draft1' }]))
  })

  it('cannot be sent with terms this page does not know', async () => {
    answers('/registration/terms', { customerTermsVersion: 'x', partnerTermsVersion: 'new' })
    worksFor(courier)
    answers('/organisations/o2/verifications', [filled])
    renderAt('/work/o2/approval')

    expect(await screen.findByText('Please reload this page')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Send for approval' })).not.toBeInTheDocument()
  })

  it('shows checked details without a form', async () => {
    worksFor(courier)
    answers('/organisations/o2/verifications', [{ ...filled, status: 'APPROVED' }])
    renderAt('/work/o2/approval')

    expect(await screen.findByText('Approved')).toBeInTheDocument()
    expect(screen.getByText('•••• 3000')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Save details' })).not.toBeInTheDocument()
    // An expiring document is replaced after the approval, too.
    expect(screen.getByRole('button', { name: 'Upload' })).toBeInTheDocument()
  })

  it('is closed to colleagues', async () => {
    worksFor(kitchen)
    renderAt('/work/o1/approval')
    expect(await screen.findByRole('alert')).toHaveTextContent('Only an owner can do this')
    expect(screen.queryByRole('link', { name: 'Approval' })).not.toBeInTheDocument()
  })
})

describe('kitchens', () => {
  it('adds a kitchen with the allergens it handles', async () => {
    worksFor(kitchenOwner)
    const sent = recorded('post', '/organisations/o1/kitchens', kitchenView)
    renderAt('/work/o1/kitchens')

    expect(await screen.findByRole('link', { name: 'West' })).toHaveAttribute('href', '/work/o1/kitchens/k1')
    for (const [label, value] of [
      ['Name', 'East'],
      ['Street', 'Hauptstrasse'],
      ['House number', '5'],
      ['Postcode', '70174'],
      ['City', 'Stuttgart'],
      ['Phone', '0711 1'],
    ] as const) {
      await userEvent.type(screen.getByLabelText(label), value)
    }
    await userEvent.click(screen.getByLabelText('Milk'))
    await userEvent.click(screen.getByRole('button', { name: 'Add kitchen' }))

    await waitFor(() =>
      expect(sent).toEqual([
        {
          name: 'East',
          street: 'Hauptstrasse',
          houseNumber: '5',
          postcode: '70174',
          city: 'Stuttgart',
          region: null,
          phone: '0711 1',
          facilities: null,
          allergens: ['MILK'],
        },
      ]),
    )
  })

  const setup: Schemas['KitchenSetupView'] = {
    kitchenId: 'k1',
    dailyPortions: 100,
    hours: [{ weekday: 'MONDAY', opens: '07:00:00', closes: '18:00:00' }],
    categories: [{ category: 'LUNCH', maxPortions: 60 }],
    cuisines: ['Punjabi'],
    diets: ['VEGAN'],
    days: [{ day: '2027-01-06', portions: 0 }],
    bookedPortions: { '2027-01-04': 42 },
  }

  it('saves what a kitchen can cook', async () => {
    worksFor(kitchenOwner)
    answers('/kitchens/k1/setup', setup)
    const sent = recorded('put', '/kitchens/k1/setup', setup)
    renderAt('/work/o1/kitchens/k1')

    const portions = await screen.findByLabelText('Portions per day')
    expect(portions).toHaveValue(100)
    expect(screen.getByText(/42 portions/)).toBeInTheDocument()
    await userEvent.clear(portions)
    await userEvent.type(portions, '120')
    await userEvent.click(screen.getByLabelText('Dinner'))
    await userEvent.click(screen.getByLabelText('Tuesday'))
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() =>
      expect(sent).toEqual([
        {
          dailyPortions: 120,
          hours: [
            { weekday: 'MONDAY', opens: '07:00', closes: '18:00' },
            { weekday: 'TUESDAY', opens: '08:00', closes: '17:00' },
          ],
          categories: [
            { category: 'LUNCH', maxPortions: 60 },
            { category: 'DINNER', maxPortions: null },
          ],
          cuisines: ['Punjabi'],
          diets: ['VEGAN'],
          days: [{ day: '2027-01-06', portions: 0 }],
        },
      ]),
    )
  })
})

describe('delivery times', () => {
  it('are chosen per area, window and weekday', async () => {
    worksFor(courier)
    answers('/organisations/areas', [
      { id: 'a2', market: 'IN', name: 'Hyderabad', timeZone: 'Asia/Kolkata', status: 'PREPARING', postcodes: ['500001'] },
      { id: 'a1', market: 'DE', name: 'Stuttgart', timeZone: 'Europe/Berlin', status: 'OPEN', postcodes: ['70173'] },
    ])
    answers('/organisations/o2/availability', [{ areaId: 'a1', window: 'MORNING', weekday: 'MONDAY' }])
    const sent = recorded('put', '/organisations/o2/availability', [])
    renderAt('/work/o2/times')

    const area = await screen.findByRole('group', { name: 'Stuttgart' })
    expect(screen.queryByRole('group', { name: 'Hyderabad' })).not.toBeInTheDocument()
    expect(within(area).getByRole('checkbox', { name: 'Monday, In the morning' })).toBeChecked()
    await userEvent.click(within(area).getByRole('checkbox', { name: 'Friday, At midday' }))
    await userEvent.click(screen.getByRole('button', { name: 'Save' }))

    await waitFor(() =>
      expect(sent).toEqual([
        {
          slots: [
            { areaId: 'a1', window: 'MORNING', weekday: 'MONDAY' },
            { areaId: 'a1', window: 'MIDDAY', weekday: 'FRIDAY' },
          ],
        },
      ]),
    )
  })
})

describe('the team page', () => {
  const bob: Schemas['ColleagueView'] = {
    userId: 'u1',
    displayName: 'Bob Example',
    role: 'STAFF',
    mayAcceptWork: false,
    hygieneConfirmed: false,
    kitchenIds: [],
  }
  beforeEach(() => {
    worksFor(kitchenOwner)
    answers('/organisations/o1/members', [
      { ...bob, userId: 'u2', displayName: 'Olga Owner', role: 'OWNER', mayAcceptWork: true },
      bob,
    ])
    answers('/organisations/o1/invitations', [])
  })

  it('changes what a colleague may do', async () => {
    const sent = recorded('put', '/organisations/o1/members/u1/access')
    renderAt('/work/o1/team')

    const card = await screen.findByRole('group', { name: 'Bob Example' })
    expect(within(card).getByText('Hygiene instruction not confirmed')).toBeInTheDocument()
    await userEvent.click(within(card).getByLabelText('May accept work'))
    await userEvent.click(within(card).getByLabelText('West'))
    await userEvent.click(within(card).getByRole('button', { name: 'Save' }))

    await waitFor(() => expect(sent).toEqual([{ mayAcceptWork: true, kitchenIds: ['k1'] }]))
  })

  it('invites a colleague and withdraws an invitation', async () => {
    answers('/organisations/o1/invitations', [
      { id: 'i1', email: 'carol@poshan.test', role: 'STAFF', mayAcceptWork: false, kitchenIds: [], expiresAt: '2027-01-08T10:00:00Z' },
    ])
    const invited = recorded('post', '/organisations/o1/invitations', {})
    const withdrawn = recorded('delete', '/organisations/o1/invitations/i1')
    renderAt('/work/o1/team')

    const form = await screen.findByRole('form', { name: 'Invite a colleague' })
    await userEvent.type(within(form).getByLabelText('Email'), 'dan@poshan.test')
    await userEvent.click(within(form).getByLabelText('West'))
    await userEvent.click(within(form).getByRole('button', { name: 'Send invitation' }))
    await waitFor(() =>
      expect(invited).toEqual([{ email: 'dan@poshan.test', role: 'STAFF', mayAcceptWork: false, kitchenIds: ['k1'] }]),
    )

    await userEvent.click(screen.getByRole('button', { name: 'Withdraw the invitation of carol@poshan.test' }))
    await waitFor(() => expect(withdrawn).toHaveLength(1))
  })

  it('removes a colleague only after a second click', async () => {
    const removed = recorded('delete', '/organisations/o1/members/u1')
    renderAt('/work/o1/team')

    const card = await screen.findByRole('group', { name: 'Bob Example' })
    await userEvent.click(within(card).getByRole('button', { name: 'Remove from the team' }))
    expect(removed).toHaveLength(0)
    await userEvent.click(within(card).getByRole('button', { name: 'Yes, remove Bob Example' }))
    await waitFor(() => expect(removed).toHaveLength(1))
  })
})

describe('checking partners', () => {
  beforeEach(() => answers('/me/permissions', ['OPERATIONS']))

  it('checks a document and decides', async () => {
    server.use(
      http.get('*/api/v1/operator/verifications', ({ request }) =>
        new URL(request.url).searchParams.get('status') === 'SUBMITTED'
          ? Response.json([{ ...filled, status: 'SUBMITTED' }])
          : Response.json([]),
      ),
    )
    const checked = recorded('post', '/operator/verifications/v1/documents/d1/check', { ...paper, result: 'PASSED' })
    const decided = recorded('post', '/operator/verifications/v1/decision', { ...filled, status: 'APPROVED' })
    renderAt('/staff/partners')

    const card = await screen.findByRole('group', { name: 'City Bikes' })
    // The day the partner entered is suggested.
    expect(within(card).getByLabelText('Valid until')).toHaveValue('2027-06-30')
    await userEvent.click(within(card).getByRole('button', { name: 'Liability insurance is fine' }))
    await waitFor(() => expect(checked).toEqual([{ result: 'PASSED', validUntil: '2027-06-30' }]))

    await userEvent.selectOptions(within(card).getByLabelText('Decision'), 'Approve')
    expect(within(card).queryByRole('option', { name: 'Stop for now' })).not.toBeInTheDocument()
    await userEvent.type(within(card).getByLabelText('Reason'), 'All papers are in order.')
    await userEvent.click(within(card).getByRole('button', { name: 'Decide' }))
    await waitFor(() => expect(decided).toEqual([{ decision: 'APPROVED', reason: 'All papers are in order.' }]))
  })

  it('shows why a decision was refused', async () => {
    answers('/operator/verifications', [{ ...filled, status: 'SUBMITTED' }])
    server.use(
      http.post('*/operator/verifications/v1/decision', () =>
        problem(403, 'You work for this partner, so somebody else has to decide.'),
      ),
    )
    renderAt('/staff/partners')
    await userEvent.type(await screen.findByLabelText('Reason'), 'Fine')
    await userEvent.click(screen.getByRole('button', { name: 'Decide' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('You work for this partner')
  })

  it('is only for staff with the permission for operations', async () => {
    answers('/me/permissions', ['FINANCE'])
    renderAt('/staff/partners')
    expect(await screen.findByRole('alert')).toHaveTextContent('You do not have the permission for this')
    expect(screen.queryByRole('link', { name: 'Partners' })).not.toBeInTheDocument()
  })
})

describe('the pay page', () => {
  const earning: Schemas['EarningView'] = {
    id: 'e1',
    organisationId: 'o1',
    organisation: 'Curry Leaf Kitchens',
    market: 'IN',
    kind: 'PORTION_COOKED',
    day: '2027-01-05',
    description: 'Dal with rice',
    amountCents: 400,
    status: 'OPEN',
    dispute: null,
    answer: null,
    statementId: null,
  }
  beforeEach(() => {
    answers('/organisations/o1/statements', [
      {
        id: 's1',
        organisationId: 'o1',
        organisation: 'Curry Leaf Kitchens',
        market: 'IN',
        month: '2026-12-01',
        status: 'PAID',
        totalCents: 40000,
        lines: [{ kind: 'PORTION_COOKED', description: 'Oats', quantity: 100, unitCents: 400, totalCents: 40000 }],
        payable: true,
        paidOn: '2027-01-05',
        bankReference: 'TX-1',
      },
    ])
    answers('/organisations/o1/earnings', [
      earning,
      { ...earning, id: 'e2', description: 'Stew', status: 'DISPUTED', dispute: 'It was two' },
    ])
  })

  it('shows an owner what was paid, and takes an objection to one line', async () => {
    worksFor({ ...kitchenOwner, market: 'IN' })
    const sent = recorded('post', '/organisations/o1/earnings/e1/dispute', earning)
    renderAt('/work/o1/pay')
    await userEvent.click(await screen.findByText('December 2026'))
    expect(screen.getByText('Paid on 5 January 2027, reference TX-1')).toBeInTheDocument()
    expect(screen.getAllByText('₹400.00')).toHaveLength(2)
    expect(screen.getByText('Cooked · 100 × ₹4.00')).toBeInTheDocument()
    expect(await screen.findByText('Not agreed yet: It was two')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'I disagree: Stew' })).not.toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'I disagree: Dal with rice' }))
    await userEvent.type(screen.getByLabelText('What is wrong?'), 'It was two portions')
    await userEvent.click(screen.getByRole('button', { name: 'Send' }))
    await waitFor(() => expect(sent).toEqual([{ note: 'It was two portions' }]))
  })

  it('is not for the staff of a partner', async () => {
    worksFor(kitchen)
    renderAt('/work/o1/pay')
    expect(await screen.findByRole('alert')).toBeInTheDocument()
    expect(screen.queryByText('December 2026')).not.toBeInTheDocument()
    expect(screen.queryByRole('link', { name: 'Pay' })).not.toBeInTheDocument()
  })
})
