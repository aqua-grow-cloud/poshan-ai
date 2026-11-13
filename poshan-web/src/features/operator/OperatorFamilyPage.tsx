import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { InvitationsPanel } from '@/components/families/InvitationsPanel'
import { MembersList } from '@/components/families/MembersList'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { StatusMessage } from '@/components/ui/status-message'
import { createAdminInvitation, fetchFamilyDetail, renewAdminInvitation, revokeAdminInvitation } from './api'

/** One family as the operator sees it: who is in it and the links for its admins. Names and roles only. */
export function OperatorFamilyPage() {
  const { familyId = '' } = useParams()
  const queryClient = useQueryClient()
  const key = ['operator', 'families', familyId] as const
  const detail = useQuery({ queryKey: key, queryFn: ({ signal }) => fetchFamilyDetail(familyId, signal) })

  return (
    <SignedInShell>
      <div className="space-y-6">
        <Link to="/operator" className="text-sm text-primary underline-offset-4 hover:underline">
          ← All families
        </Link>
        {detail.isPending ? (
          <StatusMessage title="Loading…">Getting the family.</StatusMessage>
        ) : detail.isError ? (
          <StatusMessage title="We could not load this family" tone="danger" role="alert">
            {detail.error.message}
          </StatusMessage>
        ) : (
          <>
            <h1 className="text-2xl font-semibold">{detail.data.family.name}</h1>
            <section className="space-y-3" aria-label="Members">
              <h2 className="text-lg font-semibold">Members</h2>
              {detail.data.members.length === 0 ? (
                <p className="text-sm text-muted">Nobody has joined yet. Make a link for the family admin.</p>
              ) : (
                <MembersList members={detail.data.members} />
              )}
            </section>
            <InvitationsPanel
              title="Join links for the family admin"
              forWhom="family admin"
              invitations={detail.data.invitations.filter((invitation) => invitation.role === 'FAMILY_ADMIN')}
              actions={{
                create: (label) => createAdminInvitation(familyId, label),
                renew: (invitationId) => renewAdminInvitation(familyId, invitationId),
                revoke: (invitationId) => revokeAdminInvitation(familyId, invitationId),
              }}
              onChanged={() => void queryClient.invalidateQueries({ queryKey: key })}
            />
          </>
        )}
      </div>
    </SignedInShell>
  )
}
