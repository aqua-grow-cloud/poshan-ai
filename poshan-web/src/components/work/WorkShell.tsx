import type { ReactNode } from 'react'
import { AppShell } from '@/components/layout/AppShell'
import { LegalLinks } from '@/components/legal/LegalLinks'
import { MainMenu, TextLink } from '@/components/ui/parts'
import { SignOutButton } from '@/features/authentication'
import { menuText } from './words'

type WorkShellProps = { menu?: readonly { to: string; label: string; end?: boolean }[]; children: ReactNode }

/** The page frame of the work areas. */
export function WorkShell({ menu, children }: WorkShellProps) {
  return (
    <AppShell
      account={
        <div className="flex items-center gap-4 print:hidden">
          <TextLink to="/work" className="text-sm">
            {menuText.change}
          </TextLink>
          <SignOutButton />
        </div>
      }
      footer={<LegalLinks />}
      navigation={menu ? <MainMenu label={menuText.label} entries={menu} /> : undefined}
    >
      <div className="space-y-6">{children}</div>
    </AppShell>
  )
}
