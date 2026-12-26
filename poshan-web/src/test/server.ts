import { HttpResponse, http } from 'msw'
import { setupServer } from 'msw/node'
import { ALLERGEN } from '@/components/words/words'
import type { Schemas } from '@/services/api/contract'

export const germany: Schemas['MarketView'] = {
  code: 'DE',
  name: 'Germany',
  currency: 'EUR',
  timeZone: 'Europe/Berlin',
  postcodeName: 'postcode',
  postcodePattern: '[0-9]{5}',
  postcodeExample: '70173',
  regions: [],
  addressForm: 'STREET_AND_NUMBER',
  bankAccount: 'IBAN',
  paymentNoticeHours: 0,
  vegetarianMark: false,
  allergens: ALLERGEN,
  open: true,
}
export const india: Schemas['MarketView'] = {
  code: 'IN',
  name: 'India',
  currency: 'INR',
  timeZone: 'Asia/Kolkata',
  postcodeName: 'PIN code',
  postcodePattern: '[1-9][0-9]{5}',
  postcodeExample: '500001',
  regions: ['Karnataka', 'Telangana'],
  addressForm: 'BUILDING_AND_STREET',
  bankAccount: 'ACCOUNT_AND_IFSC',
  paymentNoticeHours: 24,
  foodLicence: {
    name: 'FSSAI licence number',
    label: 'FSSAI Lic. No.',
    pattern: '[0-9]{14}',
    looks: '14 digits',
    own: '20012345000123',
  },
  vegetarianMark: true,
  allergens: { MILK: 'Milk', EGGS: 'Egg', PEANUTS: 'Nut (peanuts)', SOYBEANS: 'Soy' },
  open: false,
}

/** Network-level mock of poshan-api, by default the family pilot. Each test registers the other responses it needs. */
export const server = setupServer(
  http.get('*/api/v1/version', () => HttpResponse.json({ version: 'dev', commit: 'unknown', commercial: false })),
  http.get('*/api/v1/markets', () => HttpResponse.json([germany, india])),
  // Somebody without any work, which is what most people are.
  http.get('*/api/v1/organisations', () => HttpResponse.json([])),
  http.get('*/api/v1/me/permissions', () => HttpResponse.json([])),
)
