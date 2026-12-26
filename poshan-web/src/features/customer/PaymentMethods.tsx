import { Checkbox } from '@/components/ui/parts'
import { text } from './text'

/** The stand-in for a payment provider's card form, which takes its place once a provider is chosen. */
const TEST_CARDS = {
  'test-card': text.pay.cardWorks,
  'test-declined': text.pay.cardRefused,
  'test-action': text.pay.cardAsksBank,
} as const
export type PaymentMethod = keyof typeof TEST_CARDS

export function PaymentMethods({ value, onChange }: { value: PaymentMethod; onChange: (method: PaymentMethod) => void }) {
  return (
    <fieldset>
      <legend className="text-sm font-medium">{text.pay.method}</legend>
      <p className="text-xs text-muted">{text.pay.testOnly}</p>
      {(Object.keys(TEST_CARDS) as PaymentMethod[]).map((method) => (
        <Checkbox
          key={method}
          type="radio"
          name="payment-method"
          label={TEST_CARDS[method]}
          checked={value === method}
          onChange={() => onChange(method)}
        />
      ))}
    </fieldset>
  )
}
