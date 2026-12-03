import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { InvitationsPanel } from '@/components/families/InvitationsPanel'
import { MembersList } from '@/components/families/MembersList'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { AccountTabs } from '@/features/account/AccountTabs'
import { StatusMessage } from '@/components/ui/status-message'
import {
  createInvitation,
  fetchInvitations,
  fetchMembers,
  removeMember,
  renewInvitation,
  revokeInvitation,
} from './api'
import { useMyFamily } from '@/components/families/useMyFamily'

const keys = { members: ['family', 'members'], invitations: ['family', 'invitations'] } as const

/** The caller's own family: members and join links for an admin, a short welcome for a member. */
export function FamilyPage() {
  const family = useMyFamily()

  return (
    <SignedInShell>
      <AccountTabs />
      {family.isPending ? (
        <StatusMessage title="Loading…">Getting your family.</StatusMessage>
      ) : family.isError ? (
        <StatusMessage title="We could not load your family" tone="danger" role="alert" />
      ) : family.data === null ? (
        <StatusMessage title="You are not in a family yet">
          Ask your family admin for a join link, then open it.
        </StatusMessage>
      ) : (
        <div className="space-y-8">
          <div className="space-y-1">
            <h2 className="text-xl font-semibold">{family.data.name}</h2>
            <p className="text-sm text-muted">
              {family.data.role === 'FAMILY_ADMIN' ? 'You are a family admin.' : 'You are a member of this family.'}
            </p>
          </div>
          {family.data.role === 'FAMILY_ADMIN' ? <AdminSections /> : null}
        </div>
      )}
    </SignedInShell>
  )
}

function AdminSections() {
  const queryClient = useQueryClient()
  const members = useQuery({ queryKey: keys.members, queryFn: ({ signal }) => fetchMembers(signal) })
  const invitations = useQuery({ queryKey: keys.invitations, queryFn: ({ signal }) => fetchInvitations(signal) })
  const remove = useMutation({
    mutationFn: removeMember,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.members }),
  })

  return (
    <>
      <section className="space-y-3" aria-label="Members">
        <h2 className="text-lg font-semibold">Members</h2>
        {members.data ? (
          <MembersList
            members={members.data}
            removing={remove.isPending}
            onRemove={(member) => {
              if (window.confirm(`Remove ${member.displayName} from your family?`)) {
                remove.mutate(member.userId)
              }
            }}
          />
        ) : (
          <p className="text-sm text-muted">{members.isError ? 'Could not load members.' : 'Loading…'}</p>
        )}
        {remove.isError ? (
          <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
            {remove.error.message}
          </p>
        ) : null}
      </section>
      <InvitationsPanel
        title="Join links"
        forWhom="member"
        invitations={invitations.data ?? []}
        actions={{ create: createInvitation, renew: renewInvitation, revoke: revokeInvitation }}
        onChanged={() => void queryClient.invalidateQueries({ queryKey: keys.invitations })}
      />
    </>
  )
}
