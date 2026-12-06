import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { describe, expect, it } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'

const operator = { ...alice, roles: ['PLATFORM_OPERATOR'] }
const categories = [{ id: 'c1', name: 'Breakfast', parentId: null, recipeCount: 2 }]
const gutHealth = {
  id: 'k1',
  name: 'Gut health',
  categoryIds: ['c1'],
  attributes: [{ id: 'a1', name: 'Fibre', kind: 'SINGLE', options: [{ id: 'o1', label: 'Low' }, { id: 'o2', label: 'High' }] }],
}

function listings(classes: unknown[]) {
  server.use(
    http.get('*/api/v1/operator/categories', () => HttpResponse.json(categories)),
    http.get('*/api/v1/attribute-classes', () => HttpResponse.json(classes)),
  )
}

describe('attributes page', () => {
  it('shows each class with the categories it applies to and its attributes with their values', async () => {
    signedInAs(operator)
    listings([gutHealth])
    renderAt('/operator/catalogue/attributes')

    const section = await screen.findByRole('region', { name: 'Gut health' })
    expect(section).toHaveTextContent('Applies to: Breakfast')
    expect(section).toHaveTextContent('Fibre (one choice): Low, High')
  })

  it('adds a class under the chosen categories', async () => {
    signedInAs(operator)
    const bodies: unknown[] = []
    listings([])
    server.use(
      http.post('*/api/v1/operator/attribute-classes', async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json([gutHealth])
      }),
    )
    renderAt('/operator/catalogue/attributes')

    const form = await screen.findByRole('form', { name: 'Add a class' })
    await userEvent.type(within(form).getByLabelText('New class'), 'Gut health')
    await userEvent.click(within(form).getByRole('checkbox', { name: 'Breakfast' }))
    await userEvent.click(within(form).getByRole('button', { name: 'Add class' }))

    await screen.findByRole('region', { name: 'Gut health' })
    expect(bodies).toEqual([{ name: 'Gut health', categoryIds: ['c1'] }])
  })

  it('adds an attribute with its values, and none are asked for when it is yes or no', async () => {
    signedInAs(operator)
    const bodies: unknown[] = []
    listings([gutHealth])
    server.use(
      http.post('*/api/v1/operator/attribute-classes/k1/attributes', async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json([gutHealth])
      }),
    )
    renderAt('/operator/catalogue/attributes')

    const form = await screen.findByRole('form', { name: 'Add an attribute to Gut health' })
    await userEvent.type(within(form).getByLabelText('New attribute'), 'Good for')
    await userEvent.selectOptions(within(form).getByLabelText('Kind'), 'MULTI')
    await userEvent.type(within(form).getByLabelText('Values (comma separated)'), 'Fasting, Festival')
    await userEvent.click(within(form).getByRole('button', { name: 'Add attribute' }))
    await userEvent.type(within(form).getByLabelText('New attribute'), 'Fermented')
    await userEvent.selectOptions(within(form).getByLabelText('Kind'), 'YES_NO')

    expect(within(form).queryByLabelText('Values (comma separated)')).not.toBeInTheDocument()
    expect(bodies).toEqual([{ name: 'Good for', kind: 'MULTI', labels: ['Fasting', 'Festival'] }])
  })

  it('keeps the id of a renamed value, so recipes keep it, and says why a value cannot go', async () => {
    signedInAs(operator)
    const bodies: unknown[] = []
    listings([gutHealth])
    server.use(
      http.put('*/api/v1/operator/attributes/a1', async ({ request }) => {
        bodies.push(await request.json())
        return problem(409, "Recipes still carry the value 'Low'. Clear it from them first.")
      }),
    )
    renderAt('/operator/catalogue/attributes')

    await userEvent.click(await screen.findByRole('button', { name: 'Edit attribute Fibre' }))
    const form = screen.getByRole('form', { name: 'Edit attribute Fibre' })
    await userEvent.clear(within(form).getByLabelText('Value 2'))
    await userEvent.type(within(form).getByLabelText('Value 2'), 'Very high')
    await userEvent.click(within(form).getByRole('button', { name: 'Remove value 1' }))
    await userEvent.click(within(form).getByRole('button', { name: 'Save' }))

    expect(await screen.findByRole('alert')).toHaveTextContent("still carry the value 'Low'")
    expect(bodies).toEqual([{ name: 'Fibre', options: [{ id: 'o2', label: 'Very high' }] }])
  })
})
