import { HttpResponse, http } from 'msw'
import { setupServer } from 'msw/node'

/** Network-level mock of poshan-api, by default the family pilot. Each test registers the other responses it needs. */
export const server = setupServer(
  http.get('*/api/v1/version', () => HttpResponse.json({ version: 'dev', commit: 'unknown', commercial: false })),
)
