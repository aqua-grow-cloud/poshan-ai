import type { Member } from '@/services/api/families'
import { Button } from '@/components/ui/button'

type MembersListProps = {
  members: Member[]
  /** Given only where removing is allowed (a family admin, not the operator). */
  onRemove?: (member: Member) => void
  removing?: boolean
}

export function MembersList({ members, onRemove, removing = false }: MembersListProps) {
  return (
    <ul className="divide-y divide-border rounded-xl border border-border bg-surface">
      {members.map((member) => (
        <li key={member.userId} className="flex items-center justify-between gap-2 p-3 text-sm">
          <div>
            <p className="font-medium">{member.displayName}</p>
            <p className="text-xs text-muted">{member.role === 'FAMILY_ADMIN' ? 'Family admin' : 'Member'}</p>
          </div>
          {onRemove ? (
            <Button variant="outline" disabled={removing} onClick={() => onRemove(member)}>
              Remove
            </Button>
          ) : null}
        </li>
      ))}
    </ul>
  )
}
