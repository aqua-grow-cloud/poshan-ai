import { card, Loaded } from '@/components/ui/parts'
import { StatusMessage } from '@/components/ui/status-message'
import { useWork } from '@/components/work/useWork'
import { useSession } from '@/features/authentication'
import { Area } from './AreasPage'
import { StaffShell } from './StaffShell'
import { PERMISSION, text } from './text'
import { isOperator, isStaff } from './workStart'

/** The start page of the platform's own staff. */
export function StaffPage() {
  const state = useSession()
  const work = useWork()
  if (state.status !== 'signed-in') {
    return null
  }
  const { session } = state
  return (
    <StaffShell>
      <Loaded query={work}>
        {(data) =>
          isStaff(session, data) ? (
            <>
              <h1 className="text-2xl font-semibold">{text.staff.title}</h1>
              <section className={`${card} space-y-3`}>
                <h2 className="text-lg font-semibold">{text.staff.mine}</h2>
                {data.permissions.length === 0 ? <p className="text-sm">{text.staff.empty}</p> : null}
                <ul className="space-y-2 text-sm">
                  {data.permissions.map((permission) => (
                    <li key={permission}>
                      <span className="font-medium">{PERMISSION[permission].name}</span>
                      <span className="block text-muted">{PERMISSION[permission].what}</span>
                    </li>
                  ))}
                </ul>
              </section>
              {isOperator(session) ? (
                <ul className="grid gap-3 sm:grid-cols-2">
                  <Area to="/staff/permissions" name={text.menu.permissions} hint={text.staff.permissionsHint} />
                  <Area to="/operator/catalogue" name={text.menu.catalogue} hint={text.staff.catalogueHint} />
                </ul>
              ) : null}
            </>
          ) : (
            <StatusMessage title={text.staff.none} tone="danger" role="alert">
              {text.staff.noneHint}
            </StatusMessage>
          )
        }
      </Loaded>
    </StaffShell>
  )
}
