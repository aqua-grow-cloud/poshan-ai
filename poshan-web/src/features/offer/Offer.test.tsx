import { screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { http } from 'msw'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import type { Schemas } from '@/services/api/contract'
import { answers, meal } from '@/test/customer'
import { alice, commercialService, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'
import { recorded } from '@/test/work'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

beforeEach(() => {
  localStorage.clear()
  sessionStorage.clear()
  commercialService(true)
  signedInAs(alice)
})

describe('areas', () => {
  const area: Schemas['AreaView'] = {
    id: 'a1',
    market: 'DE',
    name: 'Stuttgart',
    timeZone: 'Europe/Berlin',
    status: 'PREPARING',
    postcodes: ['70173', '70174'],
  }
  beforeEach(() => {
    answers('/me/permissions', ['CONFIGURATION'])
    answers('/operator/areas', [area])
    answers('/operator/areas/demand', [{ market: 'DE', postcode: '80331', requests: 7 }])
    answers('/operator/areas/a1/readiness', { ready: false, missing: ['2 more approved kitchens'] })
  })

  it('shows what is missing before an area can open, and where people wait', async () => {
    renderAt('/staff/areas')

    const card = await screen.findByRole('group', { name: 'Stuttgart' })
    expect(await within(card).findByText('2 more approved kitchens')).toBeInTheDocument()
    expect(within(card).getByRole('button', { name: 'Open for customers' })).toBeDisabled()
    expect(screen.getByRole('row', { name: 'Germany 80331 7' })).toBeInTheDocument()
  })

  it('opens an area that is ready', async () => {
    answers('/operator/areas/a1/readiness', { ready: true, missing: [] })
    const opened = recorded('post', '/operator/areas/a1/open', { ...area, status: 'OPEN' })
    renderAt('/staff/areas')
    const open = await screen.findByRole('button', { name: 'Open for customers' })
    await waitFor(() => expect(open).toBeEnabled())
    await userEvent.click(open)
    await waitFor(() => expect(opened).toHaveLength(1))
  })

  it('closes an open area only after a second click', async () => {
    answers('/operator/areas', [{ ...area, status: 'OPEN' }])
    const closed = recorded('post', '/operator/areas/a1/close', { ...area, status: 'CLOSED' })
    renderAt('/staff/areas')
    await userEvent.click(await screen.findByRole('button', { name: 'Close this area' }))
    expect(closed).toHaveLength(0)
    await userEvent.click(screen.getByRole('button', { name: 'Yes, close Stuttgart' }))
    await waitFor(() => expect(closed).toHaveLength(1))
  })

  it('changes postcodes and creates areas, however the postcodes are separated', async () => {
    const changed = recorded('put', '/operator/areas/a1/postcodes', area)
    const created = recorded('post', '/operator/areas', area)
    renderAt('/staff/areas')

    const card = await screen.findByRole('group', { name: 'Stuttgart' })
    const postcodes = within(card).getByLabelText('Postcodes')
    expect(postcodes).toHaveValue('70173 70174')
    await userEvent.clear(postcodes)
    await userEvent.type(postcodes, '70173, 70176')
    await userEvent.click(within(card).getByRole('button', { name: 'Save postcodes' }))
    await waitFor(() => expect(changed).toEqual([{ postcodes: ['70173', '70176'] }]))

    const form = screen.getByRole('form', { name: 'New area' })
    await userEvent.type(within(form).getByLabelText('Name'), 'Hyderabad')
    await userEvent.selectOptions(within(form).getByLabelText('Country'), 'India (not open for customers yet)')
    expect(within(form).getByText('Like 500001, separated by spaces or commas.')).toBeInTheDocument()
    await userEvent.type(within(form).getByLabelText('Postcodes'), '500001 500001 500003')
    await userEvent.click(within(form).getByRole('button', { name: 'Create area' }))
    await waitFor(() =>
      expect(created).toEqual([{ name: 'Hyderabad', market: 'IN', postcodes: ['500001', '500003'] }]),
    )
  })

  it('creates no area before a country is chosen', async () => {
    const created = recorded('post', '/operator/areas', area)
    renderAt('/staff/areas')
    const form = await screen.findByRole('form', { name: 'New area' })
    expect(within(form).getByLabelText('Country')).toBeRequired()
    await userEvent.type(within(form).getByLabelText('Name'), 'Munich')
    await userEvent.type(within(form).getByLabelText('Postcodes'), '80331')
    await userEvent.click(within(form).getByRole('button', { name: 'Create area' }))
    expect(created).toHaveLength(0)
  })
})

describe('content review', () => {
  const author = { organisationId: 'n1', name: 'Sample Nutrition', title: 'Dietitian' }
  const recipe: Schemas['RecipeVersionView'] = {
    id: 'v1',
    recipeId: 'r1',
    organisationId: 'n1',
    versionNo: 2,
    editVersion: 1,
    status: 'SUBMITTED',
    reason: null,
    content: {
      name: 'Dal',
      description: 'Lentils.',
      category: 'LUNCH',
      cuisine: 'Punjabi',
      prepMinutes: 10,
      cookMinutes: 20,
      servings: 2,
      servingSizeG: 300,
      forSale: true,
      lines: [{ ingredientId: 'i1', quantity: 200, unit: 'GRAM', lossPercent: 5, note: null }],
      steps: ['Wash the lentils.', 'Cook them.'],
      extraAllergens: [],
      storage: 'Refrigerated',
      maxStorageCelsius: 5,
      minCoreCelsius: 75,
      shelfLifeDays: 3,
      reheating: 'Five minutes',
      mediaUrl: null,
      shared: false,
      source: {
        type: 'LICENSED',
        title: 'Old book',
        author: 'Somebody',
        link: null,
        licence: 'Letter',
        licenceUntil: '2027-12-31',
        licenceUnlimited: false,
        commercialRights: true,
        declared: true,
      },
    },
    licenceFilePresent: true,
    nutritionPerServing: { kcal: 512, proteinG: 24, carbsG: 80, fatG: 6, fibreG: null },
    missingNutrients: ['FIBRE'],
    nutritionSources: ['SAMPLE'],
    allergens: ['MILK'],
    diets: ['VEGETARIAN'],
    problems: [],
    claims: ['detox'],
  }
  const sheet: Schemas['ReviewSheetView'] = {
    kind: 'RECIPE',
    id: 'v1',
    title: 'Dal',
    author,
    recipe,
    names: { i1: 'Red lentils' },
  }
  beforeEach(() => {
    answers('/me/permissions', ['CONTENT_REVIEW'])
    answers('/operator/content/queue', [
      { kind: 'RECIPE', id: 'v1', title: 'Dal', author, submittedAt: '2026-12-20T10:00:00Z', overdue: true },
    ])
    answers('/operator/content/changed-since-review', [])
    answers('/operator/content/RECIPE/v1', sheet)
  })

  it('lists what waits and marks what waits too long', async () => {
    renderAt('/staff/content')
    expect(await screen.findByRole('link', { name: 'Dal' })).toHaveAttribute('href', '/staff/content/RECIPE/v1')
    expect(screen.getByText('Waiting too long')).toBeInTheDocument()
  })

  it('shows everything a reviewer has to check', async () => {
    renderAt('/staff/content/RECIPE/v1')
    expect(await screen.findByRole('heading', { level: 1, name: 'Dal' })).toBeInTheDocument()
    expect(screen.getByText(/Red lentils/)).toBeInTheDocument()
    expect(screen.getByText('Milk')).toBeInTheDocument()
    expect(screen.getByText('Not available')).toBeInTheDocument()
    expect(screen.getByText(/detox/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Open the licence' })).toHaveAttribute(
      'href',
      '/api/v1/operator/recipe-versions/v1/licence',
    )
  })

  it('approves only when every check is ticked', async () => {
    const sent = recorded('post', '/operator/content/RECIPE/v1/review')
    renderAt('/staff/content/RECIPE/v1')
    const approve = await screen.findByRole('button', { name: 'Approve' })
    expect(approve).toBeDisabled()
    for (const box of screen.getAllByRole('checkbox')) {
      await userEvent.click(box)
    }
    await userEvent.click(approve)
    await waitFor(() =>
      expect(sent).toEqual([
        {
          checklist: { rights: true, allergens: true, nutrition: true, foodSafety: true, claims: true },
          approve: true,
          reason: null,
        },
      ]),
    )
    expect(await screen.findByRole('heading', { level: 1, name: 'Content review' })).toBeInTheDocument()
  })

  it('sends content back with a reason', async () => {
    const sent = recorded('post', '/operator/content/RECIPE/v1/review')
    renderAt('/staff/content/RECIPE/v1')
    const back = await screen.findByRole('button', { name: 'Ask for changes' })
    expect(back).toBeDisabled()
    await userEvent.type(screen.getByLabelText('What has to change?'), 'Remove "detox".')
    await userEvent.click(back)
    await waitFor(() => expect(sent).toMatchObject([{ approve: false, reason: 'Remove "detox".' }]))
  })

  it('shows a plan with the names of its meals', async () => {
    answers('/operator/content/PLAN/p1', {
      ...sheet,
      kind: 'PLAN',
      id: 'p1',
      title: 'Veggie week',
      recipe: null,
      plan: {
        id: 'p1',
        planId: 'pp',
        organisationId: 'n1',
        versionNo: 1,
        editVersion: 1,
        status: 'SUBMITTED',
        content: {
          name: 'Veggie week',
          goal: 'Variety',
          description: 'A week.',
          weeks: 1,
          categories: ['LUNCH'],
          slots: [{ week: 1, weekday: 'MONDAY', category: 'LUNCH', option: 0, mealId: 'm1' }],
        },
        dailyNutrition: [],
        problems: [],
        claims: [],
      },
      names: { m1: 'Dal with rice' },
    })
    renderAt('/staff/content/PLAN/p1')
    expect(await screen.findByText('Dal with rice')).toBeInTheDocument()
    expect(screen.getByRole('rowheader', { name: 'Monday' })).toBeInTheDocument()
  })
})

describe('meals', () => {
  const dal = meal({ active: false, problems: ['It is not active', 'The recipe is blocked for safety'] })
  beforeEach(() => {
    answers('/me/permissions', ['OPERATIONS'])
    answers('/operator/meals', [dal])
    answers('/operator/meals/recipes', [
      { recipeId: 'r9', name: 'Poha', category: 'BREAKFAST', servingSizeG: 250, markets: ['DE', 'IN'], nutritionist: dal.nutritionist },
    ])
    answers('/operator/verifications', [
      { id: 'v1', organisationId: 'o1', organisationName: 'Curry Leaf', market: 'DE', type: 'KITCHEN', kitchenId: 'k1', kitchenName: 'West', status: 'APPROVED', insulatedTransport: false, documents: [], missingDocuments: [] },
      { id: 'v2', organisationId: 'o2', organisationName: 'Bikes', market: 'DE', type: 'DELIVERY', kitchenId: null, kitchenName: null, status: 'APPROVED', insulatedTransport: true, documents: [], missingDocuments: [] },
      { id: 'v3', organisationId: 'o3', organisationName: 'Deccan', market: 'IN', type: 'KITCHEN', kitchenId: 'k3', kitchenName: 'Old City', status: 'APPROVED', insulatedTransport: false, documents: [], missingDocuments: [] },
    ])
  })

  it('offers the tax rates of the country, the usual one first', async () => {
    renderAt('/staff/meals')
    const form = within(await screen.findByRole('region', { name: 'New meal' }))
    await userEvent.selectOptions(form.getByLabelText('Recipe'), 'Poha')
    await userEvent.selectOptions(form.getByLabelText('Country'), 'Germany')
    const tax = form.getByLabelText('VAT in percent')
    expect(tax).toHaveValue('7')
    expect(within(tax).getAllByRole('option').map((option) => option.textContent)).toEqual(['7 %', '19 %'])
  })

  it('makes a meal from a recipe, with a price in euros', async () => {
    const sent = recorded('post', '/operator/meals', dal)
    renderAt('/staff/meals')

    const form = await screen.findByRole('region', { name: 'New meal' })
    await userEvent.selectOptions(within(form).getByLabelText('Recipe'), 'Poha')
    await userEvent.selectOptions(within(form).getByLabelText('Country'), 'Germany')
    expect(within(form).getByLabelText('Portion in grams')).toHaveValue(250)
    await userEvent.type(within(form).getByLabelText('Price in EUR'), '5.55')
    await userEvent.type(within(form).getByLabelText('Packaging'), 'Bowl')
    await userEvent.click(within(form).getByLabelText('Curry Leaf: West'))
    expect(within(form).queryByLabelText(/Bikes/)).not.toBeInTheDocument()
    await userEvent.click(within(form).getByRole('button', { name: 'Create meal' }))

    await waitFor(() =>
      expect(sent).toEqual([
        {
          recipeId: 'r9',
          market: 'DE',
          meal: {
            category: 'BREAKFAST',
            portionG: 250,
            packaging: 'Bowl',
            useByDays: 2,
            priceCents: 555,
            taxPercent: 7,
            kitchenIds: ['k1'],
          },
        },
      ]),
    )
  })

  it('offers only the kitchens and the currency of the chosen country', async () => {
    answers('/operator/meals', [meal({ mealId: 'poha', name: 'Poha', market: 'IN', priceCents: 18000 })])
    renderAt('/staff/meals')

    const form = await screen.findByRole('region', { name: 'New meal' })
    await userEvent.selectOptions(within(form).getByLabelText('Recipe'), 'Poha')
    expect(within(form).getByRole('button', { name: 'Create meal' })).toBeDisabled()
    await userEvent.selectOptions(within(form).getByLabelText('Country'), 'India (not open for customers yet)')
    expect(within(form).getByLabelText('Price in INR')).toBeInTheDocument()
    expect(within(form).getByLabelText('Deccan: Old City')).toBeInTheDocument()
    expect(within(form).queryByLabelText('Curry Leaf: West')).not.toBeInTheDocument()
    expect(screen.getByText('India · Lunch · ₹180.00 · On sale')).toBeInTheDocument()
  })

  it('changes a price and says why a meal cannot be sold', async () => {
    const changed = recorded('put', '/operator/meals/dal', dal)
    renderAt('/staff/meals')
    const card = await screen.findByRole('group', { name: 'Lentils with rice' })
    expect(within(card).getByText('The recipe is blocked for safety')).toBeInTheDocument()
    expect(within(card).queryByText('It is not active')).not.toBeInTheDocument()

    await userEvent.click(within(card).getByRole('button', { name: 'Change' }))
    const price = within(card).getByLabelText('Price in EUR')
    expect(price).toHaveValue(8.9)
    await userEvent.clear(price)
    await userEvent.type(price, '9.35')
    await userEvent.click(within(card).getByRole('button', { name: 'Save' }))
    await waitFor(() => expect(changed).toMatchObject([{ priceCents: 935, kitchenIds: ['k1'] }]))
  })

  it('says why the server does not let a meal be sold', async () => {
    server.use(
      http.post('*/operator/meals/dal/activation', () => problem(409, 'No checked kitchen can cook this meal.')),
    )
    renderAt('/staff/meals')
    await userEvent.click(await screen.findByRole('button', { name: 'Sell this meal' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('No checked kitchen can cook this meal.')
  })

  it('names a meal whose recipe was withdrawn', async () => {
    answers('/operator/meals', [{ ...dal, name: '' }])
    renderAt('/staff/meals')
    expect(await screen.findByRole('group', { name: 'Meal without a published recipe' })).toBeInTheDocument()
  })

  it('takes a meal off sale', async () => {
    answers('/operator/meals', [meal()])
    const sent = recorded('post', '/operator/meals/dal/activation', dal)
    renderAt('/staff/meals')
    await userEvent.click(await screen.findByRole('button', { name: 'Stop selling' }))
    await waitFor(() => expect(sent).toEqual([{ active: false }]))
  })
})

describe('partner rates', () => {
  beforeEach(() => {
    answers('/me/permissions', ['FINANCE'])
    answers('/operator/organisations', [
      { id: 'o1', market: 'IN', type: 'KITCHEN', name: 'Curry Leaf', createdAt: '2026-12-01T10:00:00Z' },
      { id: 'o2', market: 'DE', type: 'DELIVERY', name: 'Bikes', createdAt: '2026-12-01T10:00:00Z' },
    ])
    answers('/operator/organisations/o1/rates', [{ kind: 'PORTION_COOKED', amountCents: 400, validFrom: '2026-12-01' }])
    answers('/operator/organisations/o2/rates', [])
  })

  it('shows and sets what a partner is paid', async () => {
    const sent = recorded('post', '/operator/organisations/o2/rates', [])
    renderAt('/staff/rates')
    await userEvent.selectOptions(await screen.findByLabelText('Partner'), 'Curry Leaf')
    expect(await screen.findByText('₹4.00')).toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText('Partner'), 'Bikes')
    expect(await screen.findByText('No rate agreed yet.')).toBeInTheDocument()
    await userEvent.type(screen.getByLabelText('EUR per delivered box'), '3.5')
    await userEvent.type(screen.getByLabelText('From'), '2027-01-01')
    await userEvent.click(screen.getByRole('button', { name: 'Set rate' }))
    await waitFor(() =>
      expect(sent).toEqual([{ kind: 'BOX_DELIVERED', amountCents: 350, validFrom: '2027-01-01' }]),
    )
  })
})

describe('settings', () => {
  const hyderabad: Schemas['AreaView'] = {
    id: 'a2',
    market: 'IN',
    name: 'Hyderabad',
    timeZone: 'Asia/Kolkata',
    status: 'PREPARING',
    postcodes: ['500001'],
  }
  /** Values are those of Germany and India. */
  const setting = (
    parameter: Schemas['ParameterView']['parameter'],
    current: [string, string],
    usual: [string, string],
    amount = false,
  ): Schemas['ParameterView'] => ({
    parameter,
    amount,
    values: ['DE', 'IN'].map((market, at) => ({
      market,
      currentValue: current[at] ?? '',
      defaultValue: usual[at] ?? '',
    })),
  })
  const change: Schemas['ParameterChangeView'] = {
    id: 'c1',
    parameter: 'DOOR_WAIT_MINUTES',
    market: null,
    areaId: null,
    previousValue: '10',
    value: '15',
    effectiveFrom: '2027-01-04',
    status: 'PROPOSED',
    proposedBy: 'Alice Example',
    proposedAt: '2026-12-26T10:00:00Z',
    decidedBy: null,
    decidedAt: null,
  }
  beforeEach(() => {
    answers('/me/permissions', ['CONFIGURATION'])
    answers('/operator/areas', [hyderabad])
    answers('/operator/parameters', [
      setting('WEEKLY_LOCK', ['THURSDAY 12:00', 'THURSDAY 12:00'], ['THURSDAY 12:00', 'THURSDAY 12:00']),
      setting('DOOR_WAIT_MINUTES', ['12', '12'], ['10', '10']),
      setting('LONGEST_PAUSE_WEEKS', ['8', '4'], ['8', '8']),
      setting('REFUND_SECOND_APPROVAL_CENTS', ['5000', '15000000'], ['5000', '100000'], true),
    ])
    answers('/operator/parameters/changes', [change])
  })

  it('proposes a change that somebody else decides', async () => {
    const sent = recorded('post', '/operator/parameters/changes', change)
    renderAt('/staff/settings')
    expect(await screen.findByRole('row', { name: /Minutes a driver waits at the door 12 10/ })).toBeInTheDocument()

    await userEvent.selectOptions(screen.getByLabelText('Setting'), 'The week is fixed')
    const value = screen.getByLabelText('New value')
    expect(value).toHaveValue('THURSDAY 12:00')
    await userEvent.clear(value)
    await userEvent.type(value, 'WEDNESDAY 12:00')
    await userEvent.type(screen.getByLabelText('From'), '2027-01-10')
    await userEvent.click(screen.getByRole('button', { name: 'Propose' }))
    await waitFor(() =>
      expect(sent).toEqual([
        { parameter: 'WEEKLY_LOCK', market: null, areaId: null, value: 'WEDNESDAY 12:00', effectiveFrom: '2027-01-10' },
      ]),
    )
  })

  it('shows each country where they differ, and amounts always in their currency', async () => {
    renderAt('/staff/settings')
    expect(await screen.findByRole('row', { name: /^Longest pause in weeks Germany: 8\s*India: 4 8$/ })).toBeInTheDocument()
    expect(
      screen.getByRole('row', {
        name: /second person Germany: €50.00\s*India: ₹1,50,000.00 Germany: €50.00\s*India: ₹1,000.00$/,
      }),
    ).toBeInTheDocument()
  })

  it('proposes an amount for one country, typed as money', async () => {
    const sent = recorded('post', '/operator/parameters/changes', change)
    renderAt('/staff/settings')
    const where = await screen.findByLabelText('Where it counts')
    expect(where).toHaveDisplayValue('Everywhere')

    await userEvent.selectOptions(screen.getByLabelText('Setting'), 'Refunds above this need a second person')
    expect(within(where).queryByRole('option', { name: 'Everywhere' })).not.toBeInTheDocument()
    expect(screen.getByLabelText('New amount in EUR')).toHaveValue(50)
    await userEvent.selectOptions(where, 'India')
    const amount = screen.getByLabelText('New amount in INR')
    expect(amount).toHaveValue(150_000)
    await userEvent.clear(amount)
    await userEvent.type(amount, '2500.50')
    await userEvent.type(screen.getByLabelText('From'), '2027-01-10')
    await userEvent.click(screen.getByRole('button', { name: 'Propose' }))
    await waitFor(() =>
      expect(sent).toEqual([
        {
          parameter: 'REFUND_SECOND_APPROVAL_CENTS',
          market: 'IN',
          areaId: null,
          value: '250050',
          effectiveFrom: '2027-01-10',
        },
      ]),
    )
  })

  it('proposes a value for one area and starts from what counts in its country', async () => {
    const sent = recorded('post', '/operator/parameters/changes', change)
    renderAt('/staff/settings')
    await userEvent.selectOptions(await screen.findByLabelText('Setting'), 'Longest pause in weeks')
    // Germany and India differ, so there is no one value for everywhere.
    expect(screen.getByLabelText('New value')).toHaveValue('')
    await userEvent.selectOptions(screen.getByLabelText('Where it counts'), 'Hyderabad')
    expect(screen.getByLabelText('New value')).toHaveValue('4')
    await userEvent.type(screen.getByLabelText('From'), '2027-01-10')
    await userEvent.click(screen.getByRole('button', { name: 'Propose' }))
    await waitFor(() => expect(sent).toMatchObject([{ market: null, areaId: 'a2', value: '4' }]))
  })

  it('names the place and the money of a waiting change', async () => {
    const refunds = { ...change, parameter: 'REFUND_SECOND_APPROVAL_CENTS' as const, previousValue: '100000', value: '200000' }
    answers('/operator/parameters/changes', [
      { ...refunds, id: 'c2', market: 'IN' },
      { ...refunds, id: 'c3', market: 'IN', areaId: 'a2' },
    ])
    renderAt('/staff/settings')
    expect(await screen.findAllByText('₹1,000.00 → ₹2,000.00, from 4 January 2027')).toHaveLength(2)
    expect(screen.getByText('India · Proposed by Alice Example')).toBeInTheDocument()
    expect(screen.getByText('Hyderabad · Proposed by Alice Example')).toBeInTheDocument()
  })

  it('shows why the same person cannot approve', async () => {
    server.use(
      http.post('*/operator/parameters/changes/c1/decision', () => problem(403, 'Somebody else has to decide this.')),
    )
    renderAt('/staff/settings')
    await userEvent.click(await screen.findByRole('button', { name: 'Approve' }))
    expect(await screen.findByRole('alert')).toHaveTextContent('Somebody else has to decide this.')
  })
})

it('keeps every page to the permission it needs', async () => {
  answers('/me/permissions', ['SUPPORT'])
  renderAt('/staff/areas')
  expect(await screen.findByRole('alert')).toHaveTextContent('You do not have the permission for this')
  const menu = within(screen.getByRole('navigation', { name: 'Work' }))
  expect(menu.getAllByRole('link').map((link) => link.textContent)).toEqual(['Overview', 'Complaints'])
})
