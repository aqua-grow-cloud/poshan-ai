import { NavLink } from 'react-router'
import { cn } from '@/utils/cn'
import { text } from './text'

export function DiscoverTabs() {
  return (
    <nav aria-label={text.discover.title} className="flex gap-2">
      {[
        { to: '/discover', label: text.discover.plansTab },
        { to: '/discover/meals', label: text.discover.mealsTab },
      ].map((tab) => (
        <NavLink
          key={tab.to}
          to={tab.to}
          end
          className={({ isActive }) =>
            cn(
              'flex h-10 items-center rounded-full border px-4 text-sm',
              isActive ? 'border-primary bg-primary text-primary-foreground' : 'border-border bg-surface hover:bg-background',
            )
          }
        >
          {tab.label}
        </NavLink>
      ))}
    </nav>
  )
}
