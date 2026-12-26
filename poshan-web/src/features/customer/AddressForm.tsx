import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useForm, useWatch } from 'react-hook-form'
import { z } from 'zod'
import { AddressFields } from '@/components/market/AddressFields'
import { isPostcodeOf, postcodeHelp } from '@/components/market/address'
import { useMarket, useMarkets } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { type Address, addressesKey, saveAddress } from './api'
import { Checkbox, Notice } from '@/components/ui/parts'
import type { Market } from '@/services/api/markets'
import { text } from './text'
import { chooseCountry, useCountry } from './useCountry'

const words = text.address
const required = z.string().trim().min(1, words.missing)
const formSchema = (markets: Market[]) =>
  z
    .object({
      market: z.string(),
      recipientName: required.max(100),
      street: required.max(120),
      houseNumber: required.max(80),
      postcode: z.string().trim(),
      city: required.max(80),
      region: z.string(),
      phone: required.max(30),
      instructions: z.string().trim().max(300),
      unattendedAllowed: z.boolean(),
    })
    .superRefine(({ market, postcode, region }, context) => {
      const country = markets.find(({ code }) => code === market)
      if (country && !isPostcodeOf(country, postcode)) {
        context.addIssue({ code: 'custom', path: ['postcode'], message: postcodeHelp(country) })
      }
      if (country && country.regions.length > 0 && !country.regions.includes(region)) {
        context.addIssue({ code: 'custom', path: ['region'], message: words.regionMissing })
      }
    })
type FormValues = z.infer<ReturnType<typeof formSchema>>

type AddressFormProps = { initial?: Address | undefined; recipientName?: string | null | undefined; onSaved?: () => void }

export function AddressForm({ initial, recipientName, onSaved }: AddressFormProps) {
  const queryClient = useQueryClient()
  const { country, countries } = useCountry()
  const markets = useMarkets()
  const {
    register,
    control,
    handleSubmit,
    formState: { errors },
  } = useForm<FormValues>({
    resolver: zodResolver(formSchema(markets)),
    defaultValues: initial
      ? { ...initial, region: initial.region ?? '' }
      : { market: country.code, recipientName: recipientName ?? '', region: '', instructions: '', unattendedAllowed: false },
  })
  // A country that has closed since stays in the list of somebody who lives there.
  const market = useMarket(useWatch({ control, name: 'market' }))
  const choices = countries.includes(market) ? countries : [market, ...countries]
  const save = useMutation({
    mutationFn: ({ region, ...values }: FormValues) =>
      saveAddress({ ...values, region: market.regions.length > 0 ? region : null }),
    onSuccess: async (_, values) => {
      chooseCountry(values.market)
      await queryClient.invalidateQueries({ queryKey: addressesKey })
      onSaved?.()
    },
  })

  return (
    <form
      aria-label={words.title}
      onSubmit={handleSubmit((values) => save.mutate(values))}
      className="max-w-xl space-y-4"
      noValidate
    >
      <Field
        label={words.recipient}
        autoComplete="name"
        error={errors.recipientName?.message}
        {...register('recipientName')}
      />
      {choices.length > 1 ? (
        <SelectField label={text.country} options={choices.map(({ code, name }) => [code, name])} {...register('market')} />
      ) : null}
      <AddressFields market={market} bind={(key) => ({ ...register(key), error: errors[key]?.message })} />
      <Field
        label={words.phone}
        type="tel"
        autoComplete="tel"
        hint={words.phoneHint}
        error={errors.phone?.message}
        {...register('phone')}
      />
      <Field
        label={words.instructions}
        hint={words.instructionsHint[market.addressForm]}
        error={errors.instructions?.message}
        {...register('instructions')}
      />
      <Checkbox label={words.unattended} {...register('unattendedAllowed')} />
      {save.isError ? <Notice tone="danger">{save.error.message}</Notice> : null}
      <Button type="submit" size="lg" disabled={save.isPending}>
        {save.isPending ? text.common.saving : words.save}
      </Button>
    </form>
  )
}
