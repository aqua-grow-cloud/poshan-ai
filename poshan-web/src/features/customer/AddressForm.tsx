import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { type Address, addressesKey, saveAddress } from './api'
import { Checkbox, Notice } from '@/components/ui/parts'
import { text } from './text'

const words = text.address
const required = z.string().trim().min(1, words.missing)
const formSchema = z.object({
  recipientName: required.max(120),
  street: required.max(120),
  houseNumber: required.max(20),
  postcode: z.string().trim().regex(/^\d{5}$/, text.discover.postcodeInvalid),
  city: required.max(120),
  phone: required.max(30),
  instructions: z.string().trim().max(500),
  unattendedAllowed: z.boolean(),
})
type FormValues = z.infer<typeof formSchema>

type AddressFormProps = { initial?: Address | undefined; recipientName?: string | null | undefined; onSaved?: () => void }

export function AddressForm({ initial, recipientName, onSaved }: AddressFormProps) {
  const queryClient = useQueryClient()
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<FormValues>({
    resolver: zodResolver(formSchema),
    defaultValues: initial ?? { recipientName: recipientName ?? '', instructions: '', unattendedAllowed: false },
  })
  const save = useMutation({
    mutationFn: saveAddress,
    onSuccess: async () => {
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
      <div className="grid grid-cols-[1fr_8rem] gap-4">
        <Field label={words.street} autoComplete="address-line1" error={errors.street?.message} {...register('street')} />
        <Field label={words.houseNumber} error={errors.houseNumber?.message} {...register('houseNumber')} />
      </div>
      <div className="grid grid-cols-[8rem_1fr] gap-4">
        <Field
          label={words.postcode}
          inputMode="numeric"
          autoComplete="postal-code"
          error={errors.postcode?.message}
          {...register('postcode')}
        />
        <Field label={words.city} autoComplete="address-level2" error={errors.city?.message} {...register('city')} />
      </div>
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
        hint={words.instructionsHint}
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
