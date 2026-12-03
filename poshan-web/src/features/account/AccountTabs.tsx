import { NavLink } from 'react-router'
import { cn } from '@/utils/cn'

const TABS = [
  { to: '/account', label: 'Profile', end: true },
  { to: '/account/family', label: 'Family', end: false },
  { to: '/account/food', label: 'Food preferences', end: false },
] as const

/** The heading and tab bar shared by the three account pages. */
export function AccountTabs() {
  return (
    <div className="mb-6 space-y-4">
      <h1 className="text-2xl font-semibold">Account</h1>
      <nav aria-label="Account" className="flex gap-1 border-b border-border">
        {TABS.map((tab) => (
          <NavLink
            key={tab.to}
            to={tab.to}
            end={tab.end}
            className={({ isActive }) =>
              cn(
                '-mb-px border-b-2 px-3 py-2 text-sm',
                isActive
                  ? 'border-primary font-medium text-foreground'
                  : 'border-transparent text-muted hover:text-foreground',
              )
            }
          >
            {tab.label}
          </NavLink>
        ))}
      </nav>
    </div>
  )
}
