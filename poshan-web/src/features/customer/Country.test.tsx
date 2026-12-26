import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import type { Schemas } from '@/services/api/contract'
import { address, answers, customerHas, plan } from '@/test/customer'
import { alice, commercialService, renderAt, signedInAs, signedOut } from '@/test/render'
import { germany, india, server } from '@/test/server'
import { recorded } from '@/test/work'

const flat: Schemas['AddressView'] = {
  ...address,
  market: 'IN',
  street: 'Road 12, Banjara Hills',
  houseNumber: 'Flat 4B',
  postcode: '500034',
  city: 'Hyderabad',
  region: 'Telangana',
  lines: ['Flat 4B', 'Road 12, Banjara Hills', 'Hyderabad, Telangana 500034'],
}

function bothOpen() {
  server.use(
    http.get('*/api/v1/markets', () => HttpResponse.json([germany, { ...india, open: true }])),
    http.get('*/api/v1/menu/plans', ({ request }) =>
      HttpResponse.json(
        new URL(request.url).searchParams.get('market') === 'IN'
          ? [plan({ planId: 'p2', name: 'Hyderabad week', market: 'IN', weeklyPriceCents: 72_000 })]
          : [plan()],
      ),
    ),
  )
}

beforeEach(() => {
  localStorage.clear()
  commercialService(true)
})

describe('the choice of country', () => {
  it('is not offered while only one country is open', async () => {
    signedOut()
    answers('/menu/plans', [plan()])
    renderAt('/discover')

    expect(await screen.findByRole('article', { name: 'Vegetarian week' })).toBeInTheDocument()
    expect(screen.queryByLabelText('Country')).not.toBeInTheDocument()
  })

  it('shows the plans of that country, asks for its postcode, and is remembered', async () => {
    signedOut()
    bothOpen()
    const { unmount } = renderAt('/discover')
    expect(await screen.findByRole('article', { name: 'Vegetarian week' })).toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText('Country'), 'India')
    expect(await screen.findByRole('article', { name: 'Hyderabad week' })).toBeInTheDocument()
    expect(screen.getByText('₹720.00')).toBeInTheDocument()
    expect(screen.queryByRole('article', { name: 'Vegetarian week' })).not.toBeInTheDocument()

    await userEvent.type(screen.getByLabelText('Your PIN code'), '70173')
    await userEvent.click(screen.getByRole('button', { name: 'Check' }))
    expect(screen.getByText('A PIN code in India looks like 500001.')).toBeInTheDocument()

    unmount()
    renderAt('/discover')
    expect(await screen.findByRole('article', { name: 'Hyderabad week' })).toBeInTheDocument()
  })

  it('drops the postcode of the other country', async () => {
    signedOut()
    bothOpen()
    answers('/coverage', { market: 'DE', postcode: '70173', covered: true, areaId: 'a1' })
    renderAt('/discover?postcode=70173')
    expect(await screen.findByText('We deliver to 70173.')).toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText('Country'), 'India')
    expect(screen.queryByText('We deliver to 70173.')).not.toBeInTheDocument()
    expect(await screen.findByLabelText('Your PIN code')).toHaveValue('')
  })
})

describe('an address in India', () => {
  it('asks for flat, area, PIN code and state', async () => {
    signedInAs(alice)
    customerHas({ addresses: [] })
    bothOpen()
    const sent = recorded('put', '/me/addresses', flat)
    renderAt('/start')

    const form = within(await screen.findByRole('form', { name: 'Delivery address' }))
    await userEvent.selectOptions(form.getByLabelText('Country'), 'India')
    expect(form.queryByLabelText('House number')).not.toBeInTheDocument()
    await userEvent.type(form.getByLabelText('Flat, floor and building'), 'Flat 4B')
    await userEvent.type(form.getByLabelText('Street and area'), 'Road 12, Banjara Hills')
    await userEvent.type(form.getByLabelText('PIN code'), '70173')
    await userEvent.type(form.getByLabelText('City'), 'Hyderabad')
    await userEvent.type(form.getByLabelText('Phone'), '+91 98480 22338')
    await userEvent.click(form.getByRole('button', { name: 'Save address' }))
    expect(await form.findByText('A PIN code in India looks like 500001.')).toBeInTheDocument()
    expect(form.getByText('Please choose.')).toBeInTheDocument()
    expect(sent).toEqual([])

    await userEvent.clear(form.getByLabelText('PIN code'))
    await userEvent.type(form.getByLabelText('PIN code'), '500 034')
    await userEvent.selectOptions(form.getByLabelText('State'), 'Telangana')
    await userEvent.click(form.getByRole('button', { name: 'Save address' }))
    await waitFor(() =>
      expect(sent).toEqual([
        {
          market: 'IN',
          recipientName: 'Alice Example',
          street: 'Road 12, Banjara Hills',
          houseNumber: 'Flat 4B',
          postcode: '500 034',
          city: 'Hyderabad',
          region: 'Telangana',
          phone: '+91 98480 22338',
          instructions: '',
          unattendedAllowed: false,
        },
      ]),
    )
    // From now on this customer looks at what is sold there.
    await waitFor(() => expect(localStorage.getItem('poshan.country')).toBe('IN'))
  })

  it('is shown as it is written there, and sends no state after moving to Germany', async () => {
    signedInAs(alice)
    customerHas({ addresses: [flat] })
    bothOpen()
    const sent = recorded('put', '/me/addresses', address)
    renderAt('/account')

    const section = within(await screen.findByRole('region', { name: 'Delivery address' }))
    expect(section.getByText(/Hyderabad, Telangana 500034/)).toBeInTheDocument()
    await userEvent.click(section.getByRole('button', { name: 'Change address' }))
    expect(section.getByLabelText('State')).toHaveValue('Telangana')
    await userEvent.selectOptions(section.getByLabelText('Country'), 'Germany')
    await userEvent.clear(section.getByLabelText('Postcode'))
    await userEvent.type(section.getByLabelText('Postcode'), '70173')
    await userEvent.click(section.getByRole('button', { name: 'Save address' }))

    await waitFor(() => expect(sent).toEqual([expect.objectContaining({ market: 'DE', postcode: '70173', region: null })]))
  })
})
