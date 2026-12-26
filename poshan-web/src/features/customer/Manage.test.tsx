import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Schemas } from '@/services/api/contract'
import { answers, customerHas, subscription } from '@/test/customer'
import { alice, commercialService, problem, renderAt, signedInAs, signedOut } from '@/test/render'
import { server } from '@/test/server'

const invoice: Schemas['InvoiceView'] = {
  id: 'inv1',
  market: 'DE',
  number: 'R-2027-0001',
  kind: 'INVOICE',
  issuedAt: '2026-12-31T11:00:00Z',
  seller: 'Poshan GmbH, Stuttgart',
  recipient: 'Alice Example, Herdweg 1, 70173 Stuttgart',
  lines: [{ description: 'Lentils with rice', amountCents: 890, taxPercent: 7 }],
  taxes: [{ taxPercent: 7, grossCents: 890, taxCents: 58, shares: [{ name: 'VAT', percent: 7, cents: 58 }] }],
  totalCents: 890,
}

/** Records a change of the subscription; from then on the server answers with the new state. */
function changes(method: 'put' | 'post' | 'delete', path: string, after: Schemas['SubscriptionView']) {
  const sent: unknown[] = []
  server.use(
    http[method](`*/api/v1/me/subscriptions/s1/${path}`, async ({ request }) => {
      const body = await request.text()
      sent.push(body === '' ? null : JSON.parse(body))
      answers('/me/subscriptions', [after])
      return HttpResponse.json(after)
    }),
  )
  return sent
}

beforeEach(() => {
  commercialService(true)
  signedInAs(alice)
  customerHas()
  answers('/me/subscriptions', [subscription()])
  answers('/me/subscriptions/start-weeks', ['2027-01-11', '2027-01-18', '2027-01-25'])
  answers('/me/invoices', [])
})

describe('Pausing', () => {
  it('says which weeks are paused and when meals come again, before and after', async () => {
    const sent = changes(
      'put',
      'pause',
      subscription({
        status: 'PAUSED',
        pauseFrom: '2027-01-18',
        pauseUntil: '2027-02-01',
        nextChargedWeek: '2027-02-01',
        nextChargeAt: '2027-01-28T11:00:00Z',
      }),
    )
    renderAt('/subscription')
    await userEvent.click(await screen.findByRole('button', { name: 'Pause' }))
    await userEvent.selectOptions(screen.getByLabelText('First week without meals'), '2027-01-18')
    await userEvent.selectOptions(screen.getByLabelText('How long'), '2')

    expect(screen.getByText(/No meals from 18 January 2027 to 31 January 2027/)).toBeInTheDocument()
    expect(screen.getByText(/Meals come again from 1 February 2027/)).toBeInTheDocument()
    expect(screen.getByText(/already paid for one of them, we refund it/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Pause now' }))

    expect(await screen.findByText('Your subscription is paused')).toBeInTheDocument()
    expect(screen.getByText(/Thursday 28 January at 12:00/)).toBeInTheDocument()
    expect(sent).toEqual([{ from: '2027-01-18', until: '2027-02-01' }])
  })

  it('ends a pause early', async () => {
    answers('/me/subscriptions', [subscription({ status: 'PAUSED', pauseFrom: '2027-01-11', pauseUntil: '2027-02-01' })])
    const sent = changes('delete', 'pause', subscription())
    renderAt('/subscription')
    expect(await screen.findByText(/No meals from 11 January 2027 to 31 January 2027/)).toBeInTheDocument()
    expect(screen.getByText(/A week we have refunded stays cancelled/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'End the pause' }))

    expect(await screen.findByText('Your subscription is active')).toBeInTheDocument()
    expect(sent).toHaveLength(1)
  })
})

describe('Cancelling', () => {
  it('names the last day, offers a pause once and cancels with one more click', async () => {
    const sent = changes('post', 'cancellation', subscription({ status: 'CANCELLING', endWeek: '2027-01-11' }))
    renderAt('/subscription')
    await userEvent.click(await screen.findByRole('button', { name: 'Cancel subscription' }))

    expect(screen.getByText(/No more meals and no more payments from 11 January 2027/)).toBeInTheDocument()
    expect(screen.getByText(/You can also pause/)).toBeInTheDocument()
    await userEvent.click(screen.getByRole('button', { name: 'Cancel now' }))

    expect(await screen.findByText('Your subscription is cancelled and ends soon')).toBeInTheDocument()
    expect(screen.getByText('10 January 2027')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Cancel subscription' })).not.toBeInTheDocument()
    expect(sent).toHaveLength(1)
  })

  it('shows the reason when the server refuses', async () => {
    server.use(http.post('*/api/v1/me/subscriptions/s1/cancellation', () => problem(409, 'This has already ended.')))
    renderAt('/subscription')
    await userEvent.click(await screen.findByRole('button', { name: 'Cancel subscription' }))
    await userEvent.click(screen.getByRole('button', { name: 'Cancel now' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('This has already ended.')
  })

  it('works without signing in, from every page, and gives a confirmation to keep', async () => {
    signedOut()
    answers('/menu/plans', [])
    const receipt = {
      id: 'c1',
      name: 'Alice Example',
      contractNo: 'ABCD-EFGH-JKLM',
      receivedAt: '2027-01-05T09:30:00Z',
      status: 'APPLIED',
      endWeek: '2027-01-11',
    }
    let sent: unknown
    server.use(
      http.post('*/api/v1/cancellations', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json(receipt, { status: 201 })
      }),
    )
    answers('/cancellations/c1', receipt)
    const createObjectURL = vi.fn<(content: Blob) => string>(() => 'blob:receipt')
    vi.stubGlobal('URL', Object.assign(URL, { createObjectURL, revokeObjectURL: vi.fn() }))
    renderAt('/discover')
    await userEvent.click(await screen.findByRole('link', { name: 'Cancel contracts here' }))
    await userEvent.type(await screen.findByLabelText('Name'), 'Alice Example')
    await userEvent.type(screen.getByLabelText('Email'), 'alice@poshan.test')
    await userEvent.type(screen.getByLabelText('Contract number'), 'ABCD-EFGH-JKLM')
    await userEvent.click(screen.getByRole('button', { name: 'Cancel now' }))

    expect(await screen.findByRole('heading', { name: 'We have received your cancellation' })).toBeInTheDocument()
    expect(sent).toEqual({ name: 'Alice Example', email: 'alice@poshan.test', contractNo: 'ABCD-EFGH-JKLM' })
    expect(screen.getByText('5 January 2027 at 18:30 GMT+9')).toBeInTheDocument()
    expect(screen.getByText(/ends on 10 January 2027/)).toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Save confirmation' }))
    const saved = await createObjectURL.mock.calls[0]?.[0].text()
    expect(saved).toContain('ABCD-EFGH-JKLM')
    expect(saved).toContain('5 January 2027 at 18:30 GMT+9')
  })

  it('says that a cancellation is being checked without saying what did not match', async () => {
    signedOut()
    answers('/cancellations/c2', {
      id: 'c2',
      name: 'Alice Example',
      contractNo: 'XXXX',
      receivedAt: '2027-01-05T09:30:00Z',
      status: 'IN_CHECK',
      endWeek: null,
    })
    renderAt('/cancel/c2')

    expect(await screen.findByText(/A person is checking it/)).toBeInTheDocument()
    expect(screen.getByText(/The time it arrived counts/)).toBeInTheDocument()
  })
})

describe('Card and invoices', () => {
  it('changes the card for the next payments', async () => {
    const sent = changes('post', 'payment', subscription())
    renderAt('/subscription')
    await userEvent.click(await screen.findByRole('button', { name: 'Change card' }))
    await userEvent.click(screen.getByRole('radio', { name: 'Test card that works' }))
    await userEvent.click(screen.getByRole('button', { name: 'Use this card' }))

    expect(await screen.findByText('We use this card from the next payment on.')).toBeInTheDocument()
    expect(sent).toEqual([{ paymentMethod: 'test-card' }])
  })

  it('lists invoices and credit notes, also after the subscription has ended', async () => {
    answers('/me/subscriptions', [subscription({ status: 'ENDED' })])
    answers('/me/invoices', [{ ...invoice, id: 'inv2', number: 'G-1', kind: 'CREDIT_NOTE', totalCents: -890 }, invoice])
    renderAt('/subscription')
    const list = within(await screen.findByRole('region', { name: 'Invoices' }))

    expect(await list.findByText(/Credit note/)).toBeInTheDocument()
    await userEvent.click(list.getByRole('link', { name: 'Invoice R-2027-0001' }))

    expect(await screen.findByRole('heading', { name: 'Invoice R-2027-0001' })).toBeInTheDocument()
    expect(screen.getByText('Poshan GmbH, Stuttgart')).toBeInTheDocument()
    expect(screen.getByRole('row', { name: 'Lentils with rice 7 % €8.90' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Print or save as PDF' })).toBeInTheDocument()
    const tax = within(screen.getByRole('region', { name: 'Tax in the total' }))
    expect(tax.getByText('Before tax, at 7 %').nextSibling).toHaveTextContent('€8.32')
    expect(tax.getByText('7 % VAT').nextSibling).toHaveTextContent('€0.58')
    expect(screen.queryByText('Place of supply')).not.toBeInTheDocument()
  })

  it('shows on an Indian credit note what the law asks for', async () => {
    answers('/me/invoices', [
      {
        ...invoice,
        market: 'IN',
        number: 'IN-26-27-0000002',
        kind: 'CREDIT_NOTE',
        place: 'Telangana (36)',
        serviceCode: 'SAC 996331',
        note: 'Tax is not payable on reverse charge.',
        corrects: { number: 'IN-26-27-0000001', issuedAt: '2026-12-31T11:00:00Z' },
        lines: [{ description: 'Dal', amountCents: -10000, taxPercent: 5 }],
        taxes: [
          {
            taxPercent: 5,
            grossCents: -10000,
            taxCents: -476,
            shares: [
              { name: 'CGST', percent: 2.5, cents: -238 },
              { name: 'SGST', percent: 2.5, cents: -238 },
            ],
          },
        ],
        totalCents: -10000,
      },
    ])
    renderAt('/subscription/invoices/inv1')
    expect(await screen.findByRole('heading', { name: 'Credit note IN-26-27-0000002' })).toBeInTheDocument()
    expect(screen.getByText('For invoice').nextSibling).toHaveTextContent(/^IN-26-27-0000001 of .*2026/)
    expect(screen.getByText('Place of supply').nextSibling).toHaveTextContent('Telangana (36)')
    expect(screen.getByText('SAC 996331')).toBeInTheDocument()
    expect(screen.getByText('Tax is not payable on reverse charge.')).toBeInTheDocument()
    expect(screen.getByRole('columnheader', { name: 'GST' })).toBeInTheDocument()
    expect(screen.getByText('Before tax, at 5 %').nextSibling).toHaveTextContent('-₹95.24')
    expect(screen.getByText('2.5 % CGST').nextSibling).toHaveTextContent('-₹2.38')
    expect(screen.getByText('2.5 % SGST').nextSibling).toHaveTextContent('-₹2.38')
  })
})

describe('Reporting an allergy', () => {
  it('explains what happens, then stops everything', async () => {
    let reported = 0
    server.use(
      http.post('*/api/v1/me/allergy-report', () => {
        reported += 1
        customerHas({ noAllergy: false })
        answers('/me/subscriptions', [subscription({ status: 'ENDED' })])
        return new HttpResponse(null, { status: 204 })
      }),
    )
    renderAt('/account')
    const section = within(await screen.findByRole('region', { name: 'Allergies' }))
    await userEvent.click(section.getByRole('button', { name: 'Report an allergy' }))
    expect(section.getByText(/ends at once/)).toBeInTheDocument()
    expect(section.getByText(/Do not eat meals you already have/)).toBeInTheDocument()
    expect(reported).toBe(0)

    await userEvent.click(section.getByRole('button', { name: 'Stop all meals now' }))
    await waitFor(() => expect(section.getByText(/You have not confirmed that nobody has an allergy/)).toBeInTheDocument())
    expect(reported).toBe(1)
  })

  it('can be reached from the subscription', async () => {
    renderAt('/subscription')

    expect(await screen.findByRole('link', { name: 'Report an allergy' })).toHaveAttribute('href', '/account')
  })
})
