import type { UseQueryResult } from '@tanstack/react-query'
import type { ComponentProps, ReactNode } from 'react'
import { Link, type LinkProps, NavLink } from 'react-router'
import { Button } from './button'
import { StatusMessage } from './status-message'
import { ApiError } from '@/services/api/client'
import { cn } from '@/utils/cn'
import { commonText } from '@/components/words/commonText'

/** Loading and failure look the same everywhere; the content appears once it is there. */
export function Loaded<T>({ query, children }: { query: UseQueryResult<T>; children: (data: T) => ReactNode }) {
  if (query.data !== undefined) {
    return <>{children(query.data)}</>
  }
  if (query.isPending) {
    return <StatusMessage title={commonText.loading} />
  }
  // What the server says about a refused request is meant for people; about its own faults it is not.
  const refused = query.error instanceof ApiError && query.error.status < 500
  return (
    <StatusMessage
      title={commonText.failed}
      tone="danger"
      role="alert"
      action={
        <Button variant="outline" onClick={() => void query.refetch()}>
          {commonText.retry}
        </Button>
      }
    >
      {refused ? query.error?.message : commonText.failedHint}
    </StatusMessage>
  )
}

export function Notice({ tone = 'neutral', children }: { tone?: 'neutral' | 'danger'; children: ReactNode }) {
  return (
    <div
      role={tone === 'danger' ? 'alert' : 'status'}
      className={cn(
        'space-y-2 rounded-xl border bg-surface p-4 text-sm',
        tone === 'danger' ? 'border-danger/40 text-danger' : 'border-primary/40',
      )}
    >
      {children}
    </div>
  )
}

export const card = 'rounded-xl border border-border bg-surface p-5'
export const input =
  'h-11 rounded-md border border-border bg-surface px-3 text-sm focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-primary'

export const TextLink = ({ className, ...props }: LinkProps) => (
  <Link className={cn('text-primary underline underline-offset-4 hover:no-underline', className)} {...props} />
)

/** An action inside a text, where a full button would be too loud. */
export const textButton =
  'text-left text-primary underline underline-offset-4 hover:no-underline focus-visible:outline-2 focus-visible:outline-primary'

/** The main menu of an area, below the header line. */
export function MainMenu({ label, entries }: { label: string; entries: readonly { to: string; label: string; end?: boolean }[] }) {
  return (
    <nav aria-label={label} className="mx-auto flex max-w-5xl overflow-x-auto lg:flex-wrap print:hidden px-2 sm:px-1">
      {entries.map((entry) => (
        <NavLink
          key={entry.to}
          to={entry.to}
          end={entry.end ?? false}
          className={({ isActive }) =>
            cn(
              'flex h-11 items-center whitespace-nowrap border-b-2 px-2 text-sm focus-visible:outline-2 focus-visible:-outline-offset-2 focus-visible:outline-primary sm:px-3',
              isActive
                ? 'border-primary font-medium text-foreground'
                : 'border-transparent text-muted hover:text-foreground',
            )
          }
        >
          {entry.label}
        </NavLink>
      ))}
    </nav>
  )
}

/** Facts as "name: value" pairs. */
export function Facts({ rows }: { rows: readonly (readonly [string, ReactNode])[] }) {
  return (
    <dl className="grid grid-cols-[auto_1fr] gap-x-4 gap-y-1 text-sm">
      {rows.map(([label, value]) => (
        <div key={label} className="contents">
          <dt className="text-muted">{label}</dt>
          <dd className="min-w-0 break-words">{value}</dd>
        </div>
      ))}
    </dl>
  )
}

/** A tick box, or a radio button, with a label that is easy to hit with a finger. */
export function Checkbox({
  label,
  error,
  type = 'checkbox',
  ...props
}: ComponentProps<'input'> & { label: ReactNode; error?: string | undefined }) {
  return (
    <div>
      <label className="flex min-h-10 items-start gap-2 py-2 text-sm">
        <input type={type} className="mt-0.5 size-4 shrink-0" aria-invalid={error ? true : undefined} {...props} />
        <span>{label}</span>
      </label>
      {error ? (
        <p role="alert" className="text-xs text-danger">
          {error}
        </p>
      ) : null}
    </div>
  )
}
