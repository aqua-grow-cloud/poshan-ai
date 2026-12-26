import { SelectField } from '@/components/ui/input'
import { text } from './text'
import { chooseCountry, useCountry } from './useCountry'

/** Which country's plans to show. Nothing to choose while only one is open. */
export function CountryChoice({ onChosen }: { onChosen?: () => void }) {
  const { country, countries } = useCountry()
  if (countries.length < 2) {
    return null
  }
  return (
    <div className="max-w-60">
      <SelectField
        label={text.country}
        value={country.code}
        onChange={(event) => {
          chooseCountry(event.target.value)
          onChosen?.()
        }}
        options={countries.map(({ code, name }) => [code, name])}
      />
    </div>
  )
}
