import type { ReactNode } from 'react'
import { AppShell } from '@/components/layout/AppShell'
import { LegalLinks } from '@/components/legal/LegalLinks'
import { MainMenu, TextLink } from '@/components/ui/parts'
import { SignInButton, SignOutButton, useSession } from '@/features/authentication'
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
        <div className="flex flex-wrap gap-x-4 gap-y-1">
          <TextLink to="/cancel" className="print:hidden">
            {text.cancel.link}
          </TextLink>
          <LegalLinks />
        </div>
      }
      navigation={<MainMenu label={text.menu.label} entries={signedIn ? CUSTOMER_MENU : VISITOR_MENU} />}
    >
      {children}
    </AppShell>
  )
}
