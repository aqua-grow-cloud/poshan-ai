import { zodResolver } from '@hookform/resolvers/zod'
import { useMutation, useQuery } from '@tanstack/react-query'
import { useForm } from 'react-hook-form'
import { useNavigate, useParams } from 'react-router'
import { z } from 'zod'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { cancelContract, fetchReceipt, type Receipt } from './api'
import { CustomerShell } from './CustomerShell'
import { date, momentWithYear } from '@/components/words/format'
import { card, Facts, Loaded, Notice } from '@/components/ui/parts'
import { text } from './text'
import { addDays } from './weekDates'

const words = text.cancel
const formSchema = z.object({
  name: z.string().trim().min(1, text.address.missing).max(200),
  email: z.email(text.signUp.emailInvalid).max(254),
  contractNo: z.string().trim().min(1, text.address.missing).max(40),
})

/** Works without signing in, as the law asks of every contract made online. */
export function CancelPage() {
  const navigate = useNavigate()
  const {
    register,
    handleSubmit,
    formState: { errors },
  } = useForm<z.infer<typeof formSchema>>({ resolver: zodResolver(formSchema) })
  const cancel = useMutation({
    mutationFn: cancelContract,
    onSuccess: (receipt) => void navigate(`/cancel/${receipt.id}`, { replace: true }),
  })
  return (
    <CustomerShell>
      <form
        className={`${card} mx-auto max-w-md space-y-4`}
        onSubmit={handleSubmit((values) => cancel.mutate(values))}
        noValidate
      >
        <h1 className="text-2xl font-semibold">{words.title}</h1>
        <p className="text-sm text-muted">{words.hint}</p>
        <Field label={words.name} autoComplete="name" error={errors.name?.message} {...register('name')} />
        <Field
          label={text.signUp.email}
          type="email"
          autoComplete="email"
          error={errors.email?.message}
          {...register('email')}
        />
        <Field
          label={text.subscription.contractNo}
          hint={words.contractHint}
          error={errors.contractNo?.message}
          {...register('contractNo')}
        />
        {cancel.isError ? <Notice tone="danger">{cancel.error.message}</Notice> : null}
        <Button type="submit" size="lg" className="w-full" disabled={cancel.isPending}>
          {text.manage.cancelNow}
        </Button>
      </form>
    </CustomerShell>
  )
}

export function CancelReceiptPage() {
  const { cancellationId = '' } = useParams()
  const receipt = useQuery({
    queryKey: ['cancellation', cancellationId],
    queryFn: ({ signal }) => fetchReceipt(cancellationId, signal),
  })
  return (
    <CustomerShell>
      <Loaded query={receipt}>{(data) => <Confirmation receipt={data} />}</Loaded>
    </CustomerShell>
  )
}

function Confirmation({ receipt }: { receipt: Receipt }) {
  const result = receipt.endWeek ? words.endsOn(date(addDays(receipt.endWeek, -1))) : words.status[receipt.status]
  const rows = [
    [words.name, receipt.name],
    [text.subscription.contractNo, receipt.contractNo],
    [words.receivedAt, momentWithYear(receipt.receivedAt)],
    [words.number, receipt.id],
  ] as const

  function save() {
    const content = [words.received, ...rows.map(([label, value]) => `${label}: ${value}`), result].join('\n')
    const url = URL.createObjectURL(new Blob([content], { type: 'text/plain' }))
    const link = document.createElement('a')
    link.href = url
    link.download = words.fileName
    link.click()
    URL.revokeObjectURL(url)
  }

  return (
    <article className={`${card} mx-auto max-w-xl space-y-4`}>
      <h1 className="text-2xl font-semibold">{words.received}</h1>
      <p>{result}</p>
      <Facts rows={rows} />
      <div className="flex flex-wrap gap-2 print:hidden">
        <Button onClick={save}>{words.save}</Button>
        <Button variant="outline" onClick={() => globalThis.print()}>
          {text.invoices.print}
        </Button>
      </div>
    </article>
  )
}
