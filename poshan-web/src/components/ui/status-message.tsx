import type { ReactNode } from 'react'
import { cn } from '@/utils/cn'

type StatusMessageProps = {
  title: string
  children?: ReactNode
  tone?: 'neutral' | 'danger'
  action?: ReactNode
  /** "status" for progress and results, "alert" for errors that need attention. */
  role?: 'status' | 'alert'
}

/** One consistent block for loading, empty and error states. */
export function StatusMessage({ title, children, tone = 'neutral', action, role = 'status' }: StatusMessageProps) {
  return (
    <div
      role={role}
      className={cn(
        'mx-auto flex max-w-md flex-col items-center gap-3 rounded-xl border bg-surface p-8 text-center',
        tone === 'danger' ? 'border-danger/40' : 'border-border',
      )}
    >
      <p className={cn('text-lg font-semibold', tone === 'danger' && 'text-danger')}>{title}</p>
      {children ? <div className="text-sm text-muted">{children}</div> : null}
      {action}
    </div>
  )
}
