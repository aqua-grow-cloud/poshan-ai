import type { ReactNode } from 'react'
import { NavLink } from 'react-router'
import { AppShell } from '@/components/layout/AppShell'
import { SignInButton, SignOutButton, useSession } from '@/features/authentication'
import { cn } from '@/utils/cn'
import { TextLink } from './parts'
import { text } from './text'

const DISCOVER = { to: '/discover', label: text.menu.discover }
const VISITOR_MENU = [DISCOVER, { to: '/sign-up', label: text.menu.signUp }]
const CUSTOMER_MENU = [
  { to: '/week', label: text.menu.week },
  DISCOVER,
  { to: '/subscription', label: text.menu.subscription },
  { to: '/account', label: text.menu.account },
]

/** The page frame of the customer screens. A visitor sees only what works without an account. */
export function CustomerShell({ children }: { children: ReactNode }) {
  const signedIn = useSession().status === 'signed-in'

  return (
    <AppShell
      account={<div className="print:hidden">{signedIn ? <SignOutButton /> : <SignInButton variant="outline" />}</div>}
      footer={
        <TextLink to="/cancel" className="print:hidden">
          {text.cancel.link}
        </TextLink>
      }
      navigation={
        <nav aria-label={text.menu.label} className="mx-auto flex max-w-5xl overflow-x-auto print:hidden px-2 sm:px-1">
          {(signedIn ? CUSTOMER_MENU : VISITOR_MENU).map((entry) => (
            <NavLink
              key={entry.to}
              to={entry.to}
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
      }
    >
      {children}
    </AppShell>
  )
}
