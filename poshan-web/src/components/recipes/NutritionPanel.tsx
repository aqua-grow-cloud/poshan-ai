import type { Nutrients, Nutrition } from '@/services/api/catalogue'

const ROWS: { label: string; key: keyof Nutrients; unit: string; nutrient: Nutrition['missing'][number] }[] = [
  { label: 'Energy', key: 'kcal', unit: 'kcal', nutrient: 'KCAL' },
  { label: 'Protein', key: 'proteinG', unit: 'g', nutrient: 'PROTEIN' },
  { label: 'Carbohydrate', key: 'carbsG', unit: 'g', nutrient: 'CARBS' },
  { label: 'Fat', key: 'fatG', unit: 'g', nutrient: 'FAT' },
  { label: 'Fibre', key: 'fibreG', unit: 'g', nutrient: 'FIBRE' },
]

function amount(value: number | null | undefined, unit: string, approximate: boolean): string {
  if (value === null || value === undefined) {
    return 'Not available'
  }
  return `${approximate ? '≈ ' : ''}${value.toLocaleString('en-GB', { maximumFractionDigits: 1 })} ${unit}`
}

/**
 * Nutrition computed by the server from the ingredients. A value the server could not compute is shown as
 * "Not available", never as zero, and a figure that rests on an estimated amount is marked approximate.
 */
export function NutritionPanel({ nutrition, servings }: { nutrition: Nutrition; servings: number }) {
  const hasMissing = nutrition.missing.length > 0
  return (
    <section aria-label="Nutrition" className="space-y-2">
      <h2 className="text-lg font-semibold">Nutrition</h2>
      <table className="w-full max-w-md text-sm">
        <thead>
          <tr className="text-left text-xs text-muted">
            <th scope="col" className="py-1 font-normal" />
            <th scope="col" className="py-1 font-normal">
              Per serving
            </th>
            <th scope="col" className="py-1 font-normal">
              Whole recipe ({servings})
            </th>
          </tr>
        </thead>
        <tbody>
          {ROWS.map((row) => (
            <tr key={row.key} className="border-t border-border">
              <th scope="row" className="py-1.5 text-left font-medium">
                {row.label}
              </th>
              <td className="py-1.5">{amount(nutrition.perServing[row.key], row.unit, nutrition.approximate)}</td>
              <td className="py-1.5">{amount(nutrition.total[row.key], row.unit, nutrition.approximate)}</td>
            </tr>
          ))}
        </tbody>
      </table>
      <p className="text-xs text-muted">
        Calories are calculated from protein, carbohydrate and fat (4, 4 and 9 kcal per gram). Fibre is not counted
        separately.
      </p>
      {hasMissing ? (
        <p className="text-xs text-muted">
          “Not available” means some ingredient has no data for that value (calories need protein, carbohydrate and fat), so
          no total is shown rather than a wrong one.
        </p>
      ) : null}
      {nutrition.approximate ? (
        <p className="text-xs text-muted">Approximate: at least one amount in this recipe is an estimate.</p>
      ) : null}
    </section>
  )
}
