import type { ReactNode } from 'react'
import { BetaNotice } from '@/components/service/BetaNotice'
import { APP_VERSION } from '@/utils/version'

type AppShellProps = {
  /** Right side of the header: who is signed in and the sign-out control. */
  account?: ReactNode
  /** The main menu, below the header line. */
  navigation?: ReactNode
  /** Links that every page has to offer, below the content. */
  footer?: ReactNode
  children: ReactNode
}

export function AppShell({ account, navigation, footer, children }: AppShellProps) {
  return (
    <div className="flex min-h-dvh flex-col">
      <header className="border-b border-border bg-surface">
        <BetaNotice />
        <div className="mx-auto flex max-w-5xl items-center justify-between gap-4 px-4 py-3">
          <div>
            <p className="text-lg font-semibold text-primary">Poshan AI</p>
            <p className="hidden text-xs text-muted sm:block">Eat Better. Live Healthier.</p>
          </div>
          {account}
        </div>
        {navigation}
      </header>
      <main className="mx-auto w-full max-w-5xl flex-1 px-4 py-8">{children}</main>
      <footer className="border-t border-border">
        {footer ? <div className="mx-auto max-w-5xl px-4 pt-3 text-sm">{footer}</div> : null}
        <p className="mx-auto max-w-5xl px-4 py-3 text-xs text-muted">Poshan AI · Version {APP_VERSION}</p>
      </footer>
    </div>
  )
}
