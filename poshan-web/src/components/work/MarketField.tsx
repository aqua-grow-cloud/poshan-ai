import { SelectField } from '@/components/ui/input'
import type { Market } from '@/services/api/markets'
import { marketText } from './words'

type MarketFieldProps = { markets: Market[]; value: string; onChange: (code: string) => void }

/** Which country something belongs to. It stays that way, so nothing is chosen in advance. */
export function MarketField({ markets, value, onChange }: MarketFieldProps) {
  return (
    <SelectField
      label={marketText.country}
      required
      value={value}
      onChange={(event) => onChange(event.target.value)}
      options={[
        ['', marketText.choose],
        ...markets.map(({ code, name, open }) => [code, open ? name : marketText.notOpen(name)] as const),
      ]}
    />
  )
}
