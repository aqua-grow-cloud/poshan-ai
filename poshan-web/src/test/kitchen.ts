import type { Schemas } from '@/services/api/contract'

/** Ten portions of dal for Tuesday, cooked on Monday. */
export function batch(changes: Partial<Schemas['KitchenBatchView']> = {}): Schemas['KitchenBatchView'] {
  return {
    id: 'b1',
    name: 'Dal with rice',
    category: 'LUNCH',
    serviceDate: '2027-01-05',
    productionDate: '2027-01-04',
    readyBy: '2027-01-04T16:00:00Z',
    portions: 10,
    status: 'ACCEPTED',
    respondBy: null,
    payCents: 400,
    held: false,
    changeNote: null,
    allergens: ['MILK'],
    portionG: 300,
    packaging: 'Bowl',
    steps: ['Wash the lentils.', 'Cook them.'],
    minCoreCelsius: 75,
    maxStorageCelsius: 5,
    needs: [
      { ingredientId: 'i1', name: 'Lentils', grams: 1000, gramsWithWaste: 1050 },
      { ingredientId: 'i2', name: 'Rice', grams: 800, gramsWithWaste: 840 },
    ],
    lots: [],
    coreCelsius: null,
    chilledCelsius: null,
    temperatureProblem: null,
    ...changes,
  }
}
