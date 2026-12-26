import { HttpResponse, http } from 'msw'
import type { Schemas } from '@/services/api/contract'
import { answers } from './customer'
import { alice } from './render'
import { server } from './server'

export type Organisation = Schemas['MyOrganisationView']
export const kitchen: Organisation = {
  id: 'o1',
  market: 'DE',
  type: 'KITCHEN',
  name: 'Curry Leaf Kitchens',
  role: 'STAFF',
  mayAcceptWork: false,
  hygieneConfirmed: true,
}
export const kitchenOwner: Organisation = { ...kitchen, role: 'OWNER', mayAcceptWork: true }
export const courier: Organisation = { ...kitchenOwner, id: 'o2', type: 'DELIVERY', name: 'City Bikes' }
export const operator = { ...alice, roles: ['PLATFORM_OPERATOR'] }

export const kitchenView: Schemas['KitchenView'] = {
  id: 'k1',
  organisationId: 'o1',
  name: 'West',
  street: 'Herdweg',
  houseNumber: '1',
  postcode: '70173',
  city: 'Stuttgart',
  phone: '+49 711 1234567',
  facilities: '',
  areaId: 'a1',
  allergens: [],
}

/** The signed-in person works for these organisations; each has two people, and a kitchen company one kitchen. */
export function worksFor(...organisations: Organisation[]) {
  answers('/organisations', organisations)
  for (const { id, market, type, name } of organisations) {
    answers(`/organisations/${id}`, {
      organisation: { id, market, type, name, createdAt: '2026-12-01T10:00:00Z' },
      members: [
        { userId: 'u1', displayName: 'Alice Example', role: 'STAFF', joinedAt: '2026-12-01T10:00:00Z' },
        { userId: 'u2', displayName: 'Bob Example', role: 'OWNER', joinedAt: '2026-12-01T10:00:00Z' },
      ],
    })
    answers(`/organisations/${id}/kitchens`, type === 'KITCHEN' ? [kitchenView] : [])
  }
}

/** Remembers what was sent to an address. Without an answer it replies with an empty 204. */
export function recorded(method: 'post' | 'put' | 'delete', path: string, answer?: object) {
  const sent: unknown[] = []
  server.use(
    http[method](`*/api/v1${path}`, async ({ request }) => {
      const isForm = request.headers.get('Content-Type')?.startsWith('multipart/')
      const body = await request.text()
      sent.push(isForm ? body : body ? JSON.parse(body) : null)
      return answer ? HttpResponse.json(answer) : new HttpResponse(null, { status: 204 })
    }),
  )
  return sent
}
