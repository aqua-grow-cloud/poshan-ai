import type { ChangeEvent, FocusEvent } from 'react'
import { Field, SelectField } from '@/components/ui/input'
import type { Market } from '@/services/api/markets'
import { ADDRESS_WORDS, postcodeKeys, postcodeLabel, REGION_WORDS } from './address'

type AddressKey = 'street' | 'houseNumber' | 'postcode' | 'city' | 'region'
type Control = HTMLInputElement | HTMLSelectElement
type FieldBinding = {
  name?: string
  value?: string
  required?: boolean
  error?: string | undefined
  onChange: (event: ChangeEvent<Control>) => unknown
  onBlur?: (event: FocusEvent<Control>) => unknown
  ref?: (element: Control | null) => void
}

type AddressFieldsProps = {
  market: Market
  /** Connects a field with the form around it. */
  bind: (key: AddressKey) => FieldBinding
}

/** The parts of an address, asked for as it is usual in that country. */
export function AddressFields({ market, bind }: AddressFieldsProps) {
  const words = ADDRESS_WORDS[market.addressForm]
  const postcode = (
    <Field
      label={postcodeLabel(market)}
      inputMode={postcodeKeys(market)}
      autoComplete="postal-code"
      maxLength={10}
      {...bind('postcode')}
    />
  )
  const city = <Field label={words.city} autoComplete="address-level2" maxLength={80} {...bind('city')} />

  if (market.addressForm === 'STREET_AND_NUMBER') {
    return (
      <>
        <div className="grid grid-cols-[1fr_8rem] gap-4">
          <Field label={words.street} autoComplete="address-line1" maxLength={120} {...bind('street')} />
          <Field label={words.houseNumber} maxLength={80} {...bind('houseNumber')} />
        </div>
        <div className="grid grid-cols-[8rem_1fr] gap-4">
          {postcode}
          {city}
        </div>
        <Region market={market} bind={bind} />
      </>
    )
  }
  return (
    <>
      <Field label={words.houseNumber} autoComplete="address-line1" maxLength={80} {...bind('houseNumber')} />
      <Field label={words.street} autoComplete="address-line2" maxLength={120} {...bind('street')} />
      <div className="grid grid-cols-[1fr_8rem] gap-4">
        {city}
        {postcode}
      </div>
      <Region market={market} bind={bind} />
    </>
  )
}

const Region = ({ market, bind }: AddressFieldsProps) =>
  market.regions.length > 0 ? (
    <SelectField
      label={REGION_WORDS.label}
      autoComplete="address-level1"
      options={[['', REGION_WORDS.choose], ...market.regions.map((region) => [region, region] as const)]}
      {...bind('region')}
    />
  ) : null
