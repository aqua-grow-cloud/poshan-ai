import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { StatusMessage } from '@/components/ui/status-message'
import { SignInButton } from '@/features/authentication'
import { fetchTermsVersion, signUp } from './api'
import { CustomerShell } from './CustomerShell'
import { Checkbox, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { customerTerms } from './terms'
import { text } from './text'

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
  const terms = useQuery({ queryKey: ['terms-version'], queryFn: ({ signal }) => fetchTermsVersion(signal) })

  return (
    <CustomerShell>
      <Loaded query={terms}>
        {(version) =>
          customerTerms(version) ? (
            <SignUpForm termsVersion={version} />
          ) : (
            <StatusMessage title={text.common.outdated} tone="danger" role="alert">
              {text.common.outdatedHint}
            </StatusMessage>
          )
        }
      </Loaded>
    </CustomerShell>
  )
}

function SignUpForm({ termsVersion }: { termsVersion: string }) {
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<FormValues>({
    resolver: zodResolver(formSchema),
    defaultValues: { adult: false, terms: false, marketing: false },
  })
  const create = useMutation({
    mutationFn: ({ firstName, lastName, email, password, adult, marketing }: FormValues) =>
      signUp({ firstName, lastName, email, password, adult, termsVersion, marketing }),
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
      <div>
        <Checkbox label={words.terms} error={errors.terms?.message} {...register('terms')} />
        <TextLink to="/terms" target="_blank" className="ml-6 text-sm">
          {words.readTerms}
        </TextLink>
      </div>
      <Checkbox label={words.marketing} {...register('marketing')} />
      {create.isError ? <Notice tone="danger">{create.error.message}</Notice> : null}
      <Button type="submit" size="lg" className="w-full" disabled={create.isPending}>
        {create.isPending ? text.common.saving : words.submit}
      </Button>
    </form>
  )
}
