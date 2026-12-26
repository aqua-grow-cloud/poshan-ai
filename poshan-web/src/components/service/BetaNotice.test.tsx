import { screen } from '@testing-library/react'
import { HttpResponse, http } from 'msw'
import { expect, it, vi } from 'vitest'
import { answers } from '@/test/customer'
import { alice, renderAt, signedInAs, signedOut } from '@/test/render'
import { server } from '@/test/server'

vi.mock('@/utils/navigation', () => ({ redirectTo: vi.fn() }))

const service = (beta?: boolean) =>
  server.use(
    http.get('*/api/v1/version', () =>
      HttpResponse.json({ version: 'dev', commit: 'unknown', commercial: true, ...(beta === undefined ? {} : { beta }) }),
    ),
  )
const NOTICE = 'No money is taken and no food is delivered.'

it('says on every page of a beta that nothing is sold', async () => {
  service(true)
  signedOut()
  answers('/menu/plans', [])
  const { unmount } = renderAt('/')
  expect(await screen.findByText(NOTICE)).toHaveTextContent(`Beta ${NOTICE}`)
  unmount()

  signedInAs(alice)
  answers('/me/permissions', ['SUPPORT'])
  renderAt('/staff')
  expect(await screen.findByText('Platform staff')).toBeInTheDocument()
  expect(screen.getByText(NOTICE)).toBeInTheDocument()
})

it.each([false, undefined])('says nothing of the kind when real money moves (%s)', async (beta) => {
  service(beta)
  signedInAs(alice)
  answers('/me/permissions', ['SUPPORT'])
  renderAt('/staff')
  expect(await screen.findByText('Platform staff')).toBeInTheDocument()
  expect(screen.queryByText(NOTICE)).not.toBeInTheDocument()
})
