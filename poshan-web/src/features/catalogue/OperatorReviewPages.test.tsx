import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { beforeEach, describe, expect, it } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'

const operator = { ...alice, roles: ['PLATFORM_OPERATOR'] }
const nutrients = { kcal: 347.5, proteinG: 5.6, carbsG: 40, fatG: 8, fibreG: null }
const detail = (over: object = {}) => ({
  id: 'r1',
  key: 'jeera-rice',
  name: 'Jeera rice',
  description: '',
  kind: 'MEAL',
  cuisine: 'North Indian',
  prepMinutes: 5,
  cookMinutes: 20,
  difficulty: 'EASY',
  servings: 2,
  status: 'DRAFT',
  sourceVideoRef: null,
  dietTags: [],
  categoryIds: [],
  attributeOptionIds: [],
  ingredients: [
    { ingredientId: 'i1', ingredientName: 'Basmati rice', ingredientStatus: 'DRAFT', quantityG: 160, quantityEstimated: false, note: null },
  ],
  steps: ['Cook the rice.'],
  nutrition: { total: { ...nutrients, kcal: 695 }, perServing: nutrients, missing: ['FIBRE'], approximate: false },
  warnings: ["Ingredient 'Basmati rice' is DRAFT, so this recipe cannot be published yet."],
  ...over,
})

beforeEach(() => server.use(http.get('*/api/v1/attribute-classes', () => HttpResponse.json([]))))

describe('operator recipe review', () => {
  it('shows what needs attention and offers only the moves allowed from the status', async () => {
    signedInAs(operator)
    server.use(http.get('*/api/v1/operator/recipes/r1', () => HttpResponse.json(detail())))
    server.use(http.get('*/api/v1/operator/categories', () => HttpResponse.json([])))
    renderAt('/operator/recipes/r1')

    expect(await screen.findByRole('heading', { name: 'Jeera rice' })).toBeInTheDocument()
    expect(screen.getByText(/cannot be published yet/)).toBeInTheDocument()
    expect(screen.getByRole('link', { name: 'Basmati rice' })).toHaveAttribute('href', '/operator/ingredients/i1')
    expect(screen.getByRole('button', { name: 'Mark as reviewed' })).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: 'Publish' })).not.toBeInTheDocument()
    expect(within(screen.getByRole('region', { name: 'Nutrition' })).getByText('347.5 kcal', { selector: 'td' })).toBeInTheDocument()
  })

  it('moves the recipe on and shows the new status', async () => {
    signedInAs(operator)
    let body: unknown
    server.use(
      http.get('*/api/v1/operator/recipes/r1', () => HttpResponse.json(detail())),
      http.post('*/api/v1/operator/recipes/r1/status', async ({ request }) => {
        body = await request.json()
        return HttpResponse.json(detail({ status: 'REVIEWED', warnings: [] }))
      }),
    )
    server.use(http.get('*/api/v1/operator/categories', () => HttpResponse.json([])))
    renderAt('/operator/recipes/r1')

    await userEvent.click(await screen.findByRole('button', { name: 'Mark as reviewed' }))

    expect(await screen.findByRole('button', { name: 'Publish' })).toBeInTheDocument()
    expect(screen.getByRole('button', { name: 'Send back to draft' })).toBeInTheDocument()
    expect(body).toEqual({ status: 'REVIEWED' })
    expect(screen.getByText('Reviewed')).toBeInTheDocument()
  })

  it("shows the server's reason when a move is refused", async () => {
    signedInAs(operator)
    server.use(
      http.get('*/api/v1/operator/recipes/r1', () => HttpResponse.json(detail({ status: 'REVIEWED' }))),
      http.post('*/api/v1/operator/recipes/r1/status', () =>
        problem(409, "Publish the ingredients first: 'Basmati rice' is DRAFT."),
      ),
    )
    server.use(http.get('*/api/v1/operator/categories', () => HttpResponse.json([])))
    renderAt('/operator/recipes/r1')

    await userEvent.click(await screen.findByRole('button', { name: 'Publish' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Publish the ingredients first')
    expect(screen.getByText('Reviewed')).toBeInTheDocument()
  })
})

const ingredient = (over: object = {}) => ({
  id: 'i1',
  key: 'ghee',
  name: 'Ghee',
  germanShelfName: null,
  purchaseChannel: 'INDIAN_STORE',
  groceryCategory: 'dairy',
  dietClass: 'VEGETARIAN',
  status: 'DRAFT',
  allergens: ['MILK'],
  composition: { sourceName: 'TEST-ONLY', sourceVersion: '0', sourceRecordRef: 'T-010', proteinG: 0, carbsG: 0, fatG: 100, fibreG: null },
  warnings: ['Some composition values are missing.'],
  ...over,
})

describe('operator ingredient review', () => {
  it('shows composition with its source, and a missing value as missing rather than zero', async () => {
    signedInAs(operator)
    server.use(http.get('*/api/v1/operator/ingredients/i1', () => HttpResponse.json(ingredient())))
    renderAt('/operator/ingredients/i1')

    expect(await screen.findByRole('heading', { name: 'Ghee' })).toBeInTheDocument()
    expect(screen.getByRole('row', { name: /Fibre/ })).toHaveTextContent('Missing')
    expect(screen.getByRole('row', { name: /Fat/ })).toHaveTextContent('100 g')
    expect(screen.queryByRole('row', { name: /Energy/ })).not.toBeInTheDocument()
    expect(screen.getByText(/Source: TEST-ONLY 0, record T-010/)).toBeInTheDocument()
    expect(screen.getByText(/Allergens \(information only\): milk/)).toBeInTheDocument()
  })

  it('says so when there is no composition data at all', async () => {
    signedInAs(operator)
    server.use(
      http.get('*/api/v1/operator/ingredients/i1', () =>
        HttpResponse.json(ingredient({ composition: null, warnings: ['There is no composition data.'] })),
      ),
    )
    renderAt('/operator/ingredients/i1')

    expect(await screen.findByText('There is no composition data for this ingredient.')).toBeInTheDocument()
  })

  it('moves an ingredient through the same steps', async () => {
    signedInAs(operator)
    server.use(
      http.get('*/api/v1/operator/ingredients/i1', () => HttpResponse.json(ingredient())),
      http.post('*/api/v1/operator/ingredients/i1/status', () => HttpResponse.json(ingredient({ status: 'REVIEWED' }))),
    )
    renderAt('/operator/ingredients/i1')

    await userEvent.click(await screen.findByRole('button', { name: 'Mark as reviewed' }))

    expect(await screen.findByRole('button', { name: 'Publish' })).toBeInTheDocument()
  })
})
