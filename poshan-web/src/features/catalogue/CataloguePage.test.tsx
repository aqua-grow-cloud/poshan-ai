import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { describe, expect, it } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'

const operator = { ...alice, roles: ['PLATFORM_OPERATOR'] }
const recipe = { id: 'r1', key: 'sambar', name: 'Sambar', kind: 'MEAL', cuisine: 'South Indian', status: 'DRAFT', servings: 4, totalMinutes: 45 }
const ingredient = { id: 'i1', key: 'toor-dal', name: 'Toor dal', status: 'REVIEWED', dietClass: 'VEGAN' }

function lists() {
  server.use(
    http.get('*/api/v1/operator/recipes', () => HttpResponse.json([recipe])),
    http.get('*/api/v1/operator/ingredients', () => HttpResponse.json([ingredient])),
  )
}

const fileOf = (text: string) => new File([text], 'catalogue.json', { type: 'application/json' })

describe('catalogue page', () => {
  it('lists recipes and ingredients with their review status', async () => {
    signedInAs(operator)
    lists()
    renderAt('/operator/catalogue')

    expect(await screen.findByRole('link', { name: /Sambar/ })).toHaveAttribute('href', '/operator/recipes/r1')
    expect(screen.getByRole('link', { name: /Toor dal/ })).toHaveAttribute('href', '/operator/ingredients/i1')
    expect(within(screen.getByRole('link', { name: /Sambar/ })).getByText('Draft')).toBeInTheDocument()
    expect(within(screen.getByRole('link', { name: /Toor dal/ })).getByText('Reviewed')).toBeInTheDocument()
  })

  it('asks the API for one status when a filter is chosen', async () => {
    signedInAs(operator)
    const seen: (string | null)[] = []
    server.use(
      http.get('*/api/v1/operator/recipes', ({ request }) => {
        seen.push(new URL(request.url).searchParams.get('status'))
        return HttpResponse.json([])
      }),
      http.get('*/api/v1/operator/ingredients', () => HttpResponse.json([])),
    )
    renderAt('/operator/catalogue')
    await screen.findAllByText('No recipes here.')

    await userEvent.selectOptions(screen.getByLabelText('Show'), 'PUBLISHED')

    await screen.findAllByText('No recipes here.')
    expect(seen).toEqual([null, 'PUBLISHED'])
  })

  it('imports a file and reports what was created', async () => {
    signedInAs(operator)
    lists()
    let sent: unknown
    server.use(
      http.post('*/api/v1/operator/catalogue/import', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json({ applied: true, ingredientsCreated: 15, ingredientsUpdated: 0, recipesCreated: 5, recipesUpdated: 0, problems: [] })
      }),
    )
    renderAt('/operator/catalogue')

    await userEvent.upload(await screen.findByLabelText('Catalogue file (.json)'), fileOf('{"formatVersion":1}'))

    expect(await screen.findByRole('status', { name: '' })).toBeDefined()
    expect(await screen.findByText(/15 ingredients created, 0 updated; 5\s+recipes created, 0 updated/)).toBeInTheDocument()
    expect(sent).toEqual({ formatVersion: 1 })
  })

  it('shows every problem when an import is refused, and says nothing was imported', async () => {
    signedInAs(operator)
    lists()
    server.use(
      http.post('*/api/v1/operator/catalogue/import', () =>
        HttpResponse.json(
          {
            applied: false,
            ingredientsCreated: 0,
            ingredientsUpdated: 0,
            recipesCreated: 0,
            recipesUpdated: 0,
            problems: ["Recipe 'sambar' uses ingredient 'x', which is neither in the file nor in the catalogue.", "Recipe key 'sambar' appears twice."],
          },
          { status: 422 },
        ),
      ),
    )
    renderAt('/operator/catalogue')

    await userEvent.upload(await screen.findByLabelText('Catalogue file (.json)'), fileOf('{"formatVersion":1}'))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Nothing was imported')
    expect(alert).toHaveTextContent("uses ingredient 'x'")
    expect(alert).toHaveTextContent("appears twice")
  })

  it('does not send a file that is not JSON', async () => {
    signedInAs(operator)
    lists()
    let called = false
    server.use(
      http.post('*/api/v1/operator/catalogue/import', () => {
        called = true
        return HttpResponse.json({})
      }),
    )
    renderAt('/operator/catalogue')

    await userEvent.upload(await screen.findByLabelText('Catalogue file (.json)'), fileOf('not json {'))

    expect(await screen.findByRole('alert')).toHaveTextContent('not valid JSON')
    expect(called).toBe(false)
  })

  it("shows the API's refusal to someone who is not the operator", async () => {
    signedInAs(alice)
    server.use(
      http.get('*/api/v1/operator/recipes', () => problem(403, 'Only the platform operator can do this.')),
      http.get('*/api/v1/operator/ingredients', () => problem(403, 'Only the platform operator can do this.')),
    )
    renderAt('/operator/catalogue')

    expect((await screen.findAllByRole('alert'))[0]).toHaveTextContent('We could not load')
  })
})

describe('catalogue page: moving many ingredients at once', () => {
  const dal = { id: 'i1', key: 'toor-dal', name: 'Toor dal', status: 'REVIEWED', dietClass: 'VEGAN' }
  const ghee = { id: 'i2', key: 'ghee', name: 'Ghee', status: 'REVIEWED', dietClass: 'VEGETARIAN' }
  const rice = { id: 'i3', key: 'rice', name: 'Rice', status: 'DRAFT', dietClass: 'VEGAN' }

  function listOf(items: unknown[]) {
    server.use(
      http.get('*/api/v1/operator/recipes', () => HttpResponse.json([])),
      http.get('*/api/v1/operator/ingredients', () => HttpResponse.json(items)),
    )
  }

  it('publishes everything ticked in one request and says how many moved', async () => {
    signedInAs(operator)
    listOf([dal, ghee])
    let sent: unknown
    server.use(
      http.post('*/api/v1/operator/ingredients/status', async ({ request }) => {
        sent = await request.json()
        return HttpResponse.json([
          { ...dal, status: 'PUBLISHED' },
          { ...ghee, status: 'PUBLISHED' },
        ])
      }),
    )
    renderAt('/operator/catalogue')

    await userEvent.click(await screen.findByLabelText('Select all shown'))
    await userEvent.click(screen.getByRole('button', { name: 'Publish (2)' }))

    expect(await screen.findByText('Publish: 2 ingredients.')).toBeInTheDocument()
    expect(sent).toEqual({ ids: ['i1', 'i2'], status: 'PUBLISHED' })
    expect(screen.getByLabelText('Select Toor dal')).not.toBeChecked()
  })

  it('offers no move for a mix of states', async () => {
    signedInAs(operator)
    listOf([dal, rice])
    renderAt('/operator/catalogue')

    await userEvent.click(await screen.findByLabelText('Select Toor dal'))
    await userEvent.click(screen.getByLabelText('Select Rice'))

    expect(screen.getByText('Pick ingredients in the same state to move them together.')).toBeInTheDocument()
    expect(screen.queryByRole('button', { name: /Publish|Mark reviewed/ })).toBeNull()
  })

  it('shows the refusal and keeps the selection when the server says no', async () => {
    signedInAs(operator)
    listOf([dal])
    server.use(
      http.post('*/api/v1/operator/ingredients/status', () =>
        problem(409, "Nothing was changed. 'Toor dal': A published recipe uses this ingredient."),
      ),
    )
    renderAt('/operator/catalogue')

    await userEvent.click(await screen.findByLabelText('Select Toor dal'))
    await userEvent.click(screen.getByRole('button', { name: 'Publish (1)' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('Nothing was changed')
    expect(screen.getByLabelText('Select Toor dal')).toBeChecked()
  })
})
