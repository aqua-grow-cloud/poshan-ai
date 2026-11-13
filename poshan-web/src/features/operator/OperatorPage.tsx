import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Link, useNavigate } from 'react-router'
import { SignedInShell } from '@/components/layout/SignedInShell'
import { Button } from '@/components/ui/button'
import { StatusMessage } from '@/components/ui/status-message'
import { createFamily, fetchFamilies } from './api'

const familiesKey = ['operator', 'families'] as const

/** The platform operator's list of families, and the form to add one. */
export function OperatorPage() {
  const queryClient = useQueryClient()
  const navigate = useNavigate()
  const families = useQuery({ queryKey: familiesKey, queryFn: ({ signal }) => fetchFamilies(signal) })
  const [name, setName] = useState('')
  const create = useMutation({
    mutationFn: () => createFamily(name.trim(), ''),
    onSuccess: async (family) => {
      setName('')
      await queryClient.invalidateQueries({ queryKey: familiesKey })
      await navigate(`/operator/families/${family.id}`)
    },
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    if (name.trim()) {
      create.mutate()
    }
  }

  return (
    <SignedInShell>
      <div className="space-y-6">
        <h1 className="text-2xl font-semibold">Families</h1>
        <form onSubmit={submit} className="flex flex-wrap items-end gap-2">
          <div className="space-y-1">
            <label htmlFor="family-name" className="text-sm font-medium">
              New family name
            </label>
            <input
              id="family-name"
              value={name}
              maxLength={100}
              onChange={(event) => setName(event.target.value)}
              className="h-10 w-64 rounded-md border border-border bg-surface px-3 text-sm"
            />
          </div>
          <Button type="submit" disabled={create.isPending || !name.trim()}>
            Create family
          </Button>
        </form>
        {create.isError ? (
          <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
            {create.error.message}
          </p>
        ) : null}

        {families.isPending ? (
          <StatusMessage title="Loading…">Getting the families.</StatusMessage>
        ) : families.isError ? (
          <StatusMessage title="We could not load the families" tone="danger" role="alert" />
        ) : families.data.length === 0 ? (
          <p className="text-sm text-muted">No families yet. Create the first one above.</p>
        ) : (
          <ul className="divide-y divide-border rounded-xl border border-border bg-surface">
            {families.data.map((family) => (
              <li key={family.id}>
                <Link to={`/operator/families/${family.id}`} className="flex items-center justify-between gap-2 p-3 text-sm hover:bg-background">
                  <span className="font-medium">{family.name}</span>
                  <span className="text-xs text-muted">
                    {family.memberCount} members · {family.pendingInvitationCount} links waiting
                  </span>
                </Link>
              </li>
            ))}
          </ul>
        )}
      </div>
    </SignedInShell>
  )
}
