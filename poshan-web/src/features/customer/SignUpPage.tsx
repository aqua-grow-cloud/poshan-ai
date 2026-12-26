import { zodResolver } from '@hookform/resolvers/zod'
import { keepPreviousData, useMutation, useQuery } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { StatusMessage } from '@/components/ui/status-message'
import { SignInButton } from '@/features/authentication'
import { AcceptTerms } from '@/components/legal/AcceptTerms'
import { type Legal, legalOf } from '@/services/api/legal'
import { signUp } from './api'
import { CountryChoice } from './CountryChoice'
import { CustomerShell } from './CustomerShell'
import { Checkbox, Loaded, Notice } from '@/components/ui/parts'
import { text } from './text'
import { useCountry } from './useCountry'

const words = text.signUp
const formSchema = z
  .object({
    firstName: z.string().trim().min(1, words.firstNameMissing).max(80),
    lastName: z.string().trim().min(1, words.lastNameMissing).max(80),
    email: z.email(words.emailInvalid).max(254),
    password: z.string().min(8, words.passwordShort).max(128),
    confirmPassword: z.string(),
    adult: z.boolean().refine((value) => value, words.adultMissing),
    terms: z.boolean().refine((value) => value, words.termsMissing),
    marketing: z.boolean(),
  })
  .refine((form) => form.password === form.confirmPassword, {
    path: ['confirmPassword'],
    message: words.passwordsDiffer,
  })
type FormValues = z.infer<typeof formSchema>

export function SignUpPage() {
  const { country } = useCountry()
  const legal = useQuery({
    ...legalOf(country.code),
    // The form stays while the terms of another country load, with everything typed into it.
    placeholderData: keepPreviousData,
  })

  return (
    <CustomerShell>
      <Loaded query={legal}>{(shown) => <SignUpForm legal={shown} />}</Loaded>
    </CustomerShell>
  )
}

function SignUpForm({ legal }: { legal: Legal }) {
  const { country } = useCountry()
  const {
    register,
    resetField,
    handleSubmit,
    formState: { errors },
  } = useForm<FormValues>({
    resolver: zodResolver(formSchema),
    defaultValues: { adult: false, terms: false, marketing: false },
  })
  const create = useMutation({
    mutationFn: ({ firstName, lastName, email, password, adult, marketing }: FormValues) =>
      signUp({ firstName, lastName, email, password, adult, market: legal.market, termsVersion: legal.customerTerms.version, marketing }),
  })

  if (create.isSuccess) {
    // The same words whether or not the address already has an account, so they must be true for both.
    return (
      <StatusMessage title={words.done} action={<SignInButton size="lg" />}>
        <p>{words.doneHint}</p>
        <p className="mt-2">{words.doneHaveAccount}</p>
      </StatusMessage>
    )
  }

  return (
    <form
      onSubmit={handleSubmit((values) => create.mutate(values))}
      className="mx-auto max-w-md space-y-4 rounded-xl border border-border bg-surface p-6"
      noValidate
    >
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <div className="space-y-3 text-sm text-muted">
        <p>{words.haveAccount}</p>
        <SignInButton variant="outline" />
      </div>
      <div className="grid gap-4 sm:grid-cols-2">
        <Field label={words.firstName} autoComplete="given-name" error={errors.firstName?.message} {...register('firstName')} />
        <Field label={words.lastName} autoComplete="family-name" error={errors.lastName?.message} {...register('lastName')} />
      </div>
      <Field label={words.email} type="email" autoComplete="email" error={errors.email?.message} {...register('email')} />
      <Field
        label={words.password}
        type="password"
        autoComplete="new-password"
        hint={words.passwordHint}
        error={errors.password?.message}
        {...register('password')}
      />
      <Field
        label={words.confirmPassword}
        type="password"
        autoComplete="new-password"
        error={errors.confirmPassword?.message}
        {...register('confirmPassword')}
      />
      <Checkbox label={words.adult} error={errors.adult?.message} {...register('adult')} />
      {/* Whoever changes the country has not agreed to its terms yet. */}
      <CountryChoice onChosen={() => resetField('terms')} />
      <AcceptTerms market={country} error={errors.terms?.message} {...register('terms')} />
      <Checkbox label={words.marketing} {...register('marketing')} />
      {create.isError ? <Notice tone="danger">{create.error.message}</Notice> : null}
      <Button type="submit" size="lg" className="w-full" disabled={create.isPending || legal.market !== country.code}>
        {create.isPending ? text.common.saving : words.submit}
      </Button>
    </form>
  )
}
