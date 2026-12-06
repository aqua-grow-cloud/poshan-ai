import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HttpResponse, http } from 'msw'
import { describe, expect, it } from 'vitest'
import { alice, problem, renderAt, signedInAs } from '@/test/render'
import { server } from '@/test/server'

const operator = { ...alice, roles: ['PLATFORM_OPERATOR'] }
const breakfast = { id: 'c1', name: 'Breakfast', parentId: null, recipeCount: 2 }
const southIndian = { id: 'c2', name: 'South Indian', parentId: 'c1', recipeCount: 1 }

describe('categories page', () => {
  it('shows the tree with counts, children under their parent', async () => {
    signedInAs(operator)
    server.use(http.get('*/api/v1/operator/categories', () => HttpResponse.json([southIndian, breakfast])))
    renderAt('/operator/catalogue/categories')

    const items = await screen.findAllByRole('listitem')
    expect(items[0]).toHaveTextContent('Breakfast (2 recipes)')
    expect(items[1]).toHaveTextContent('South Indian (1 recipe)')
  })

  it('adds a category under a parent and shows the tree the server answers with', async () => {
    signedInAs(operator)
    const bodies: unknown[] = []
    server.use(
      http.get('*/api/v1/operator/categories', () => HttpResponse.json([breakfast])),
      http.post('*/api/v1/operator/categories', async ({ request }) => {
        bodies.push(await request.json())
        return HttpResponse.json([breakfast, southIndian])
      }),
    )
    renderAt('/operator/catalogue/categories')
    await screen.findByRole('button', { name: 'Edit Breakfast' })

    await userEvent.type(screen.getByLabelText('New category'), 'South Indian')
    await userEvent.selectOptions(screen.getByLabelText('Under'), 'c1')
    await userEvent.click(screen.getByRole('button', { name: 'Add' }))

    await screen.findByRole('button', { name: 'Edit South Indian' })
    expect(bodies).toEqual([{ name: 'South Indian', parentId: 'c1' }])
  })

  it('says why a category cannot be deleted', async () => {
    signedInAs(operator)
    server.use(
      http.get('*/api/v1/operator/categories', () => HttpResponse.json([breakfast])),
      http.delete('*/api/v1/operator/categories/c1', () =>
        problem(409, 'This category has subcategories. Move or delete them first.'),
      ),
    )
    renderAt('/operator/catalogue/categories')

    await userEvent.click(await screen.findByRole('button', { name: 'Delete Breakfast' }))

    expect(await screen.findByRole('alert')).toHaveTextContent('has subcategories')
  })

  it('does not offer a category itself or its children as its new parent', async () => {
    signedInAs(operator)
    server.use(http.get('*/api/v1/operator/categories', () => HttpResponse.json([breakfast, southIndian])))
    renderAt('/operator/catalogue/categories')

    await userEvent.click(await screen.findByRole('button', { name: 'Edit Breakfast' }))

    const options = within(screen.getByRole('form', { name: 'Edit Breakfast' })).getAllByRole('option')
    expect(options.map((option) => option.textContent)).toEqual(['Top level'])
  })
})
