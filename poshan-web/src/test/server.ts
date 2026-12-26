import { HttpResponse, http } from 'msw'
import { setupServer } from 'msw/node'

/** Network-level mock of poshan-api, by default the family pilot. Each test registers the other responses it needs. */
export const server = setupServer(
  http.get('*/api/v1/version', () => HttpResponse.json({ version: 'dev', commit: 'unknown', commercial: false })),
  http.get('*/api/v1/markets', () =>
    HttpResponse.json([
      { code: 'DE', name: 'Germany', currency: 'EUR', timeZone: 'Europe/Berlin', postcodeExample: '70173', open: true },
      { code: 'IN', name: 'India', currency: 'INR', timeZone: 'Asia/Kolkata', postcodeExample: '500001', open: false },
    ]),
  ),
  // Somebody without any work, which is what most people are.
  http.get('*/api/v1/organisations', () => HttpResponse.json([])),
  http.get('*/api/v1/me/permissions', () => HttpResponse.json([])),
)
