import { Link } from 'react-router'
import { card, Loaded } from '@/components/ui/parts'
import { useWork } from '@/components/work/useWork'
import { useSession } from '@/features/authentication'
import { ORGANISATION_TYPE, ROLE } from '@/components/work/words'
import { text } from './text'
import { isStaff } from '@/components/work/access'
import { WorkShell } from '@/components/work/WorkShell'

/** Everything one account is used for. Rights never add up: each area has only its own. */
export function AreasPage() {
  const state = useSession()
  const work = useWork()
  if (state.status !== 'signed-in') {
    return null
  }
  return (
    <WorkShell>
      <h1 className="text-2xl font-semibold">{text.areas.title}</h1>
      <Loaded query={work}>
        {(data) => (
          <ul aria-label={text.areas.list} className="grid gap-3 sm:grid-cols-2">
            {isStaff(state.session, data) ? (
              <Area to="/staff" name={text.areas.staff} hint={text.areas.staffHint} />
            ) : null}
            {data.organisations.map((item) => (
              <Area
                key={item.id}
                to={`/work/${item.id}`}
                name={item.name}
                hint={`${ORGANISATION_TYPE[item.type]} · ${ROLE[item.role]}`}
              />
            ))}
            <Area to="/week" name={text.areas.customer} hint={text.areas.customerHint} />
          </ul>
        )}
      </Loaded>
    </WorkShell>
  )
}

export function Area({ to, name, hint }: { to: string; name: string; hint: string }) {
  return (
    <li>
      <Link
        to={to}
        className={`${card} block h-full hover:bg-background focus-visible:outline-2 focus-visible:outline-primary`}
        aria-label={name}
      >
        <span className="block font-medium">{name}</span>
        <span className="mt-1 block text-sm text-muted">{hint}</span>
      </Link>
    </li>
  )
}
