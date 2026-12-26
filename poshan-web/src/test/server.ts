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
  taxName: 'VAT',
  taxRates: [7, 19],
  partnerTaxNumber: { name: 'tax number', pattern: '.{1,40}' },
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
  taxName: 'GST',
  taxRates: [5, 18],
  partnerTaxNumber: { name: 'PAN', pattern: '[A-Z]{5}[0-9]{4}[A-Z]', looks: 'five letters, four digits and a letter' },
  partnerSalesTaxNumber: { name: 'GSTIN', pattern: '[0-9A-Z]{15}', looks: 'two digits for the state, the PAN' },
  open: false,
}

/** Every country has its own words, so that a test sees which ones are shown. */
export const legal = (market: string): Schemas['LegalView'] => {
  const text = (name: string) => ({
    version: `${market}-2026-12-draft2`,
    draft: true,
    text: `${name} of ${market}.\n\n# Prices\nAll prices include tax.\n- first point\n- second point`,
  })
  return {
    market,
    seller: `Seller in ${market}`,
    companyDetails: `Register of ${market}`,
    customerCare: 'care@poshan.test',
    complaintsContact: 'A. Rao, Grievance Officer',
    customerTerms: text('Customer terms'),
    partnerTerms: text('Partner terms'),
    privacy: text('Privacy notice'),
  }
}

/** Network-level mock of poshan-api, by default the family pilot. Each test registers the other responses it needs. */
export const server = setupServer(
  http.get('*/api/v1/version', () => HttpResponse.json({ version: 'dev', commit: 'unknown', commercial: false })),
  http.get('*/api/v1/markets', () => HttpResponse.json([germany, india])),
  http.get('*/api/v1/markets/:market/legal', ({ params }) => HttpResponse.json(legal(String(params.market)))),
  // Somebody without any work, which is what most people are.
  http.get('*/api/v1/organisations', () => HttpResponse.json([])),
  http.get('*/api/v1/me/permissions', () => HttpResponse.json([])),
)
