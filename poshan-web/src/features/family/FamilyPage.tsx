import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { InvitationsPanel } from '@/components/families/InvitationsPanel'
import { MembersList } from '@/components/families/MembersList'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { AccountTabs } from '@/features/account/AccountTabs'
import { StatusMessage } from '@/components/ui/status-message'
import {
  changeMemberRole,
  createInvitation,
  fetchInvitations,
  fetchMembers,
  removeMember,
  renameFamily,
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
          {family.data.role === 'FAMILY_ADMIN' ? <AdminSections familyName={family.data.name} /> : null}
        </div>
      )}
    </SignedInShell>
  )
}

function AdminSections({ familyName }: { familyName: string }) {
  const queryClient = useQueryClient()
  const members = useQuery({ queryKey: keys.members, queryFn: ({ signal }) => fetchMembers(signal) })
  const invitations = useQuery({ queryKey: keys.invitations, queryFn: ({ signal }) => fetchInvitations(signal) })
  const remove = useMutation({
    mutationFn: removeMember,
    onSuccess: () => queryClient.invalidateQueries({ queryKey: keys.members }),
  })

  const changeRole = useMutation({
    mutationFn: changeMemberRole,
    // The caller's own role can change too, so everything under ['family'] is refreshed.
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['family'] }),
  })

  return (
    <>
      <RenameForm currentName={familyName} />
      <section className="space-y-3" aria-label="Members">
        <h2 className="text-lg font-semibold">Members</h2>
        {members.data ? (
          <MembersList
            members={members.data}
            removing={remove.isPending || changeRole.isPending}
            onChangeRole={(member) =>
              changeRole.mutate({
                userId: member.userId,
                role: member.role === 'FAMILY_ADMIN' ? 'FAMILY_MEMBER' : 'FAMILY_ADMIN',
              })
            }
            onRemove={(member) => {
              if (window.confirm(`Remove ${member.displayName} from your family?`)) {
                remove.mutate(member.userId)
              }
            }}
          />
        ) : (
          <p className="text-sm text-muted">{members.isError ? 'Could not load members.' : 'Loading…'}</p>
        )}
        {remove.isError || changeRole.isError ? (
          <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
            {(remove.error ?? changeRole.error)?.message}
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

function RenameForm({ currentName }: { currentName: string }) {
  const queryClient = useQueryClient()
  const [editing, setEditing] = useState(false)
  const [name, setName] = useState(currentName)
  const rename = useMutation({
    mutationFn: renameFamily,
    onSuccess: (saved) => {
      queryClient.setQueryData(['family'], saved)
      setEditing(false)
    },
  })

  if (!editing) {
    return (
      <div>
        <Button
          variant="outline"
          onClick={() => {
            setName(currentName)
            setEditing(true)
          }}
        >
          Rename family
        </Button>
      </div>
    )
  }

  const submit = (event: FormEvent) => {
    event.preventDefault()
    if (name.trim()) {
      rename.mutate(name.trim())
    }
  }

  return (
    <form onSubmit={submit} className="max-w-sm space-y-3" aria-label="Rename family">
      <Field
        label="Family name"
        value={name}
        maxLength={100}
        onChange={(event) => setName(event.target.value)}
        error={rename.isError ? rename.error.message : undefined}
      />
      <div className="flex gap-2">
        <Button type="submit" disabled={rename.isPending || !name.trim()}>
          Save name
        </Button>
        <Button type="button" variant="outline" onClick={() => setEditing(false)}>
          Cancel
        </Button>
      </div>
    </form>
  )
}
