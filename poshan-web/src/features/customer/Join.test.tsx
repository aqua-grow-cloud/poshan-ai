import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { afterEach, beforeEach, describe, expect, it } from 'vitest'
import { address, answers, customerHas, plan } from '@/test/customer'
import { alice, commercialService, problem, renderAt, signedInAs, signedOut } from '@/test/render'
import { server } from '@/test/server'

const TERMS = { customerTermsVersion: '2026-12-draft1', partnerTermsVersion: '2026-12-draft1' }

/** Keeps what was sent to the API. */
function records(method: 'post' | 'put', path: string, answer: () => Response) {
  const sent: unknown[] = []
  server.use(
    http[method](`*/api/v1${path}`, async ({ request }) => {
      const body = await request.text()
      sent.push(body === '' ? null : JSON.parse(body))
      return answer()
    }),
  )
  return sent
}
const done = () => new HttpResponse(null, { status: 204 })

beforeEach(() => commercialService(true))
afterEach(() => localStorage.clear())

describe('Creating an account', () => {
  beforeEach(() => {
    signedOut()
    answers('/registration/terms', TERMS)
  })

  async function fillIn() {
    await userEvent.type(await screen.findByLabelText('First name'), 'Carla')
    await userEvent.type(screen.getByLabelText('Last name'), 'Customer')
    await userEvent.type(screen.getByLabelText('Email'), 'carla@poshan.test')
    await userEvent.type(screen.getByLabelText('Password'), 'only-for-tests')
    await userEvent.type(screen.getByLabelText('Confirm password'), 'only-for-tests')
  }

  it('sends the form, with news by email only if the customer ticks it', async () => {
    const sent = records('post', '/registration', () => new HttpResponse(null, { status: 202 }))
    renderAt('/sign-up')
    await fillIn()
    expect(screen.getByRole('checkbox', { name: /news/ })).not.toBeChecked()
    await userEvent.click(screen.getByRole('checkbox', { name: /18 or older/ }))
    await userEvent.click(screen.getByRole('checkbox', { name: /accept the terms/ }))
    await userEvent.click(screen.getByRole('button', { name: 'Create my account' }))

    expect(await screen.findByText('Check your email')).toBeInTheDocument()
    expect(screen.getByText(/Your password has not changed/)).toBeInTheDocument()
    expect(sent).toEqual([
      {
        firstName: 'Carla',
        lastName: 'Customer',
        email: 'carla@poshan.test',
        password: 'only-for-tests',
        adult: true,
        termsVersion: '2026-12-draft1',
        marketing: false,
      },
    ])
  })

  it('sends people who already have an account to sign in, before they type a new password', async () => {
    renderAt('/sign-up')

    expect(await screen.findByText(/Already have an account\?/)).toHaveTextContent(
      'Signing up again does not change your password.',
    )
    expect(within(screen.getByRole('main')).getByRole('button', { name: 'Sign in' })).toBeInTheDocument()
  })

  it('needs an adult who accepts the terms', async () => {
    const sent = records('post', '/registration', () => new HttpResponse(null, { status: 202 }))
    renderAt('/sign-up')
    await fillIn()
    await userEvent.click(screen.getByRole('button', { name: 'Create my account' }))

    expect(await screen.findByText('You have to be an adult to create an account.')).toBeInTheDocument()
    expect(screen.getByText('Please accept the terms to continue.')).toBeInTheDocument()
    expect(sent).toEqual([])
  })

  it('does not take consent to terms this page does not know', async () => {
    answers('/registration/terms', { ...TERMS, customerTermsVersion: '2030-v9' })
    renderAt('/sign-up')

    expect(await screen.findByRole('alert')).toHaveTextContent('Please reload this page')
  })

  it('shows the terms and says that they are a draft', async () => {
    renderAt('/terms')

    expect(await screen.findByRole('heading', { name: 'Terms' })).toBeInTheDocument()
    expect(await screen.findByText(/This is a draft/)).toBeInTheDocument()
  })
})

describe('Confirming the email address', () => {
  it('uses the token of the link once and takes it out of the address bar', async () => {
    signedOut()
    const sent = records('post', '/registration/verify', done)
    renderAt('/verify-email#secret-token')

    expect(await screen.findByText('Your email address is confirmed')).toBeInTheDocument()
    expect(sent).toEqual([{ token: 'secret-token' }])
    expect(window.location.hash).toBe('')
  })

  it('explains a link that does not work', async () => {
    signedOut()
    server.use(http.post('*/api/v1/registration/verify', () => problem(422, 'This link has expired.')))
    renderAt('/verify-email#old')

    expect(await screen.findByRole('alert')).toHaveTextContent('This link has expired.')
  })
})

describe('Getting started', () => {
  it('asks for one thing after the other, starting with the email address', async () => {
    signedInAs({ ...alice, emailVerified: false })
    customerHas({ wishes: false, noAllergy: false, addresses: [] })
    const sent = records('post', '/me/email-verification', () => new HttpResponse(null, { status: 202 }))
    renderAt('/')

    expect(await screen.findByRole('heading', { name: 'Getting started' })).toBeInTheDocument()
    expect(await screen.findByText('alice@poshan.test')).toBeInTheDocument()
    expect(screen.queryByRole('form', { name: 'Food wishes' })).not.toBeInTheDocument()

    await userEvent.click(screen.getByRole('button', { name: 'Send the email again' }))
    expect(await screen.findByText(/We have sent another email/)).toBeInTheDocument()
    expect(sent).toHaveLength(1)
  })

  it('saves food wishes and says that they do not protect against allergies', async () => {
    signedInAs(alice)
    customerHas({ wishes: false, noAllergy: false, addresses: [] })
    answers('/ingredients', [{ id: 'i7', name: 'Coriander' }])
    const sent = records('put', '/me/dietary-profile', () => {
      customerHas({ noAllergy: false, addresses: [] })
      return HttpResponse.json({
        diet: 'VEGAN',
        excludedIngredients: [{ id: 'i7', name: 'Coriander' }],
        cuisines: [],
        goals: ['HIGH_FIBRE'],
        noAllergyConfirmed: false,
        saved: true,
      })
    })
    renderAt('/start')
    const form = within(await screen.findByRole('form', { name: 'Food wishes' }))
    expect(form.getByText(/not a protection against allergies/)).toBeInTheDocument()

    await userEvent.click(form.getByRole('radio', { name: 'Vegan' }))
    await userEvent.type(form.getByLabelText('Search ingredients to avoid'), 'cori')
    await userEvent.click(await form.findByRole('button', { name: 'Avoid Coriander' }))
    await userEvent.click(form.getByRole('checkbox', { name: 'High in fibre' }))
    await userEvent.click(form.getByRole('button', { name: 'Save food wishes' }))

    expect(await screen.findByRole('button', { name: 'Confirm: no allergy' })).toBeInTheDocument()
    expect(sent).toEqual([{ diet: 'VEGAN', excludedIngredientIds: ['i7'], cuisines: [], goals: ['HIGH_FIBRE'] }])
  })

  it('records that nobody has an allergy only after the box is ticked', async () => {
    signedInAs(alice)
    customerHas({ noAllergy: false, addresses: [] })
    const sent = records('post', '/me/consents/no-allergy-declaration', () => {
      customerHas({ addresses: [] })
      return done()
    })
    renderAt('/start')
    const confirm = await screen.findByRole('button', { name: 'Confirm: no allergy' })
    expect(screen.getByText(/you can still look at plans and meals/)).toBeInTheDocument()
    expect(confirm).toBeDisabled()

    await userEvent.click(screen.getByRole('checkbox', { name: /no food allergies/ }))
    await userEvent.click(confirm)

    expect(await screen.findByRole('form', { name: 'Delivery address' })).toBeInTheDocument()
    expect(sent).toEqual([{ textVersion: '2026-11-v1' }])
  })

  it('saves the address and goes on with the plan chosen before signing in', async () => {
    localStorage.setItem('poshan.chosen-plan', 'p1')
    signedInAs(alice)
    customerHas({ addresses: [] })
    answers('/menu/plans/p1', plan())
    const sent = records('put', '/me/addresses', () => {
      customerHas()
      return HttpResponse.json(address)
    })
    renderAt('/')
    const form = within(await screen.findByRole('form', { name: 'Delivery address' }))
    expect(form.getByLabelText('Name on the door')).toHaveValue('Alice Example')
    await userEvent.type(form.getByLabelText('Street'), 'Herdweg')
    await userEvent.type(form.getByLabelText('House number'), '1')
    await userEvent.type(form.getByLabelText('Postcode'), '70173')
    await userEvent.type(form.getByLabelText('City'), 'Stuttgart')
    await userEvent.type(form.getByLabelText('Phone'), '+49 711 1234567')
    await userEvent.click(form.getByRole('button', { name: 'Save address' }))

    expect(await screen.findByRole('heading', { name: 'You are ready' })).toBeInTheDocument()
    expect(await screen.findByRole('link', { name: 'Continue with Vegetarian week' })).toBeInTheDocument()
    expect(sent).toEqual([
      {
        market: 'DE',
        recipientName: 'Alice Example',
        street: 'Herdweg',
        houseNumber: '1',
        postcode: '70173',
        city: 'Stuttgart',
        region: null,
        phone: '+49 711 1234567',
        instructions: '',
        unattendedAllowed: false,
      },
    ])
  })

  it('says when we do not deliver to the saved address', async () => {
    signedInAs(alice)
    customerHas({ addresses: [{ ...address, postcode: '10115', covered: false }] })
    renderAt('/start')

    expect(await screen.findByText(/We do not deliver to 10115 yet/)).toBeInTheDocument()
    expect(screen.getByRole('form', { name: 'Delivery address' })).toBeInTheDocument()
    expect(screen.queryByRole('heading', { name: 'You are ready' })).not.toBeInTheDocument()
  })
})

describe('Choosing a plan', () => {
  it('is remembered for after signing up', async () => {
    signedOut()
    answers('/menu/plans/p1', plan())
    answers('/registration/terms', TERMS)
    renderAt('/discover/plans/p1')
    await userEvent.click(await screen.findByRole('button', { name: 'Choose this plan' }))

    expect(await screen.findByRole('heading', { name: 'Create an account' })).toBeInTheDocument()
    expect(localStorage.getItem('poshan.chosen-plan')).toBe('p1')
  })
})

describe('Account', () => {
  it('changes the address later and says from when it counts', async () => {
    signedInAs(alice)
    customerHas({ addresses: [address, { ...address, street: 'Seestraße', lines: ['Seestraße 1', '70173 Stuttgart'], validFromWeek: '2027-01-11' }] })
    records('put', '/me/addresses', () => HttpResponse.json(address))
    renderAt('/account')

    const section = within(await screen.findByRole('region', { name: 'Delivery address' }))
    expect(await section.findByText(/Herdweg 1/)).toBeInTheDocument()
    expect(section.getByText(/From the week of 11 January 2027/)).toBeInTheDocument()

    await userEvent.click(section.getByRole('button', { name: 'Change address' }))
    expect(section.getByText(/A change counts from the next week that is not fixed yet/)).toBeInTheDocument()
    await userEvent.click(section.getByRole('button', { name: 'Save address' }))
    await waitFor(() => expect(section.queryByRole('form')).not.toBeInTheDocument())
  })
})
