import type { ComponentProps } from 'react'
import { cn } from '@/utils/cn'

type FieldProps = ComponentProps<'input'> & { label: string; error?: string | undefined; hint?: string }

type SelectFieldProps = ComponentProps<'select'> & {
  label: string
  options: readonly (readonly [string, string])[]
  error?: string | undefined
}

/** A labelled list to choose one value from. */
export function SelectField({ label, options, error, id, className, ...props }: SelectFieldProps) {
  const fieldId = id ?? props.name ?? label
  return (
    <div className="space-y-1">
      <label htmlFor={fieldId} className="text-sm font-medium">
        {label}
      </label>
      <select
        id={fieldId}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? `${fieldId}-error` : undefined}
        className={cn(
          'h-10 w-full rounded-md border border-border bg-surface px-3 text-sm focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-primary',
          error && 'border-danger',
          className,
        )}
        {...props}
      >
        {options.map(([value, name]) => (
          <option key={value} value={value}>
            {name}
          </option>
        ))}
      </select>
      {error ? (
        <p id={`${fieldId}-error`} className="text-xs text-danger">
          {error}
        </p>
      ) : null}
    </div>
  )
}

/** A labelled text field with its error message announced next to it. */
export function Field({ label, error, hint, id, className, ...props }: FieldProps) {
  const fieldId = id ?? props.name ?? label
  const errorId = `${fieldId}-error`
  return (
    <div className="space-y-1">
      <label htmlFor={fieldId} className="text-sm font-medium">
        {label}
      </label>
      <input
        id={fieldId}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? errorId : undefined}
        className={cn(
          'h-10 w-full rounded-md border border-border bg-surface px-3 text-sm focus-visible:outline-2 focus-visible:outline-offset-1 focus-visible:outline-primary',
          error && 'border-danger',
          className,
        )}
        {...props}
      />
      {hint && !error ? <p className="text-xs text-muted">{hint}</p> : null}
      {error ? (
        <p id={errorId} className="text-xs text-danger">
          {error}
        </p>
      ) : null}
    </div>
  )
}
