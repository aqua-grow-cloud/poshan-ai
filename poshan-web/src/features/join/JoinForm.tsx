import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { StatusMessage } from '@/components/ui/status-message'
import { redirectTo } from '@/utils/navigation'
import { LOGIN_URL } from '@/features/authentication/api'
import { join } from './api'
import { declarationText } from '@/components/profile/declaration'

const formSchema = z
  .object({
    firstName: z.string().trim().min(1, 'Enter your first name.').max(80),
    lastName: z.string().trim().min(1, 'Enter your last name.').max(80),
    email: z.email('Enter a valid email address.').max(254),
    password: z.string().min(8, 'Use at least 8 characters.').max(128),
    confirmPassword: z.string(),
    declared: z.boolean().refine((value) => value, 'Please confirm this to continue.'),
  })
  .refine((form) => form.password === form.confirmPassword, {
    path: ['confirmPassword'],
    message: 'The two passwords are not the same.',
  })

type FormValues = z.infer<typeof formSchema>

type JoinFormProps = { token: string; familyName: string; declarationVersion: string }

export function JoinForm({ token, familyName, declarationVersion }: JoinFormProps) {
  const text = declarationText(declarationVersion)
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<FormValues>({ resolver: zodResolver(formSchema), defaultValues: { declared: false } })

  const mutation = useMutation({
    mutationFn: (values: FormValues) =>
      join({
        token,
        firstName: values.firstName,
        lastName: values.lastName,
        email: values.email,
        password: values.password,
        declarationVersion,
      }),
  })

  if (mutation.isSuccess) {
    return (
      <StatusMessage
        title="Your account is ready"
        action={
          <Button size="lg" onClick={() => redirectTo(LOGIN_URL)}>
            Sign in
          </Button>
        }
      >
        Welcome to the {familyName} family. Sign in with the email and password you just chose.
      </StatusMessage>
    )
  }

  if (!text) {
    return (
      <StatusMessage title="Please reload this page" tone="danger" role="alert">
        This page is out of date. Reload it and try again.
      </StatusMessage>
    )
  }

  return (
    <form
      onSubmit={handleSubmit((values) => mutation.mutate(values))}
      className="mx-auto max-w-md space-y-4 rounded-xl border border-border bg-surface p-6"
      noValidate
    >
      <div className="space-y-1">
        <h1 className="text-2xl font-semibold">Join the {familyName} family</h1>
        <p className="text-sm text-muted">Create your Poshan AI account. It takes a minute.</p>
      </div>
      <div className="grid gap-4 sm:grid-cols-2">
        <Field label="First name" autoComplete="given-name" error={errors.firstName?.message} {...register('firstName')} />
        <Field label="Last name" autoComplete="family-name" error={errors.lastName?.message} {...register('lastName')} />
      </div>
      <Field label="Email" type="email" autoComplete="email" error={errors.email?.message} {...register('email')} />
      <Field
        label="Password"
        type="password"
        autoComplete="new-password"
        hint="At least 8 characters."
        error={errors.password?.message}
        {...register('password')}
      />
      <Field
        label="Confirm password"
        type="password"
        autoComplete="new-password"
        error={errors.confirmPassword?.message}
        {...register('confirmPassword')}
      />
      <div className="space-y-1">
        <label className="flex items-start gap-2 text-sm">
          <input type="checkbox" className="mt-1" {...register('declared')} />
          <span>{text}</span>
        </label>
        {errors.declared ? <p className="text-xs text-danger">{errors.declared.message}</p> : null}
      </div>
      {mutation.isError ? (
        <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
          {mutation.error.message}
        </p>
      ) : null}
      <Button type="submit" size="lg" className="w-full" disabled={mutation.isPending}>
        {mutation.isPending ? 'Creating your account…' : 'Create my account'}
      </Button>
    </form>
  )
}
