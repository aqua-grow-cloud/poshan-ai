import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Button } from '@/components/ui/button'
import { card, input, Loaded, Notice } from '@/components/ui/parts'
import { workKey } from '@/components/work/useWork'
import { STAFF_PERMISSIONS, staffPermissionSchema, type StaffPermission } from '@/services/api/work'
import { fetchStaff, givePermission, removePermission, type StaffMember, staffKey } from './api'
import { StaffShell } from '@/components/work/StaffShell'
import { PERMISSION } from '@/components/work/words'
import { text } from './text'

/** The operator decides who may do what. The server refuses everybody else. */
export function StaffPermissionsPage() {
  const staff = useQuery({ queryKey: staffKey, queryFn: ({ signal }) => fetchStaff(signal) })
  return (
    <StaffShell>
      <div className="space-y-1">
        <h1 className="text-2xl font-semibold">{text.permissions.title}</h1>
        <p className="text-sm text-muted">{text.permissions.intro}</p>
      </div>
      <Loaded query={staff}>
        {(people) => (
          <>
            <GiveForm />
            <People people={people} />
          </>
        )}
      </Loaded>
    </StaffShell>
  )
}

/** The operator may change their own permissions too, so both lists are read again. */
function useRefresh() {
  const queryClient = useQueryClient()
  return () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: staffKey }),
      queryClient.invalidateQueries({ queryKey: workKey }),
    ])
}

function GiveForm() {
  const refresh = useRefresh()
  const [email, setEmail] = useState('')
  const [permission, setPermission] = useState<StaffPermission>('OPERATIONS')
  const give = useMutation({
    mutationFn: givePermission,
    onSuccess: async () => {
      setEmail('')
      await refresh()
    },
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    give.mutate({ email: email.trim(), permission })
  }

  return (
    <form onSubmit={submit} aria-label={text.permissions.give} className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{text.permissions.give}</h2>
      <div className="flex flex-wrap items-end gap-3">
        <div className="min-w-0 flex-1 basis-60 space-y-1">
          <label htmlFor="staff-email" className="block text-sm font-medium">
            {text.permissions.email}
          </label>
          <input
            id="staff-email"
            type="email"
            required
            maxLength={254}
            aria-describedby="staff-email-hint"
            value={email}
            onChange={(event) => setEmail(event.target.value)}
            className={`${input} w-full`}
          />
        </div>
        <div className="space-y-1">
          <label htmlFor="staff-permission" className="block text-sm font-medium">
            {text.permissions.permission}
          </label>
          <select
            id="staff-permission"
            value={permission}
            onChange={(event) => setPermission(staffPermissionSchema.parse(event.target.value))}
            className={input}
          >
            {STAFF_PERMISSIONS.map((value) => (
              <option key={value} value={value}>
                {PERMISSION[value].name}
              </option>
            ))}
          </select>
        </div>
        <Button type="submit" className="h-11" disabled={give.isPending}>
          {text.permissions.submit}
        </Button>
      </div>
      <p id="staff-email-hint" className="text-xs text-muted">
        {text.permissions.emailHint}
      </p>
      <p className="text-sm text-muted">{PERMISSION[permission].what}</p>
      {give.isError ? <Notice tone="danger">{give.error.message}</Notice> : null}
    </form>
  )
}

function People({ people }: { people: StaffMember[] }) {
  const refresh = useRefresh()
  const remove = useMutation({ mutationFn: removePermission, onSuccess: refresh })
  return (
    <section className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{text.permissions.list}</h2>
      {people.length === 0 ? <p className="text-sm text-muted">{text.permissions.nobody}</p> : null}
      {remove.isError ? <Notice tone="danger">{remove.error.message}</Notice> : null}
      <ul className="divide-y divide-border text-sm">
        {people.map((person) => (
          <li key={person.userId} className="grid gap-2 py-3 sm:grid-cols-2">
            <div className="min-w-0">
              <span className="font-medium">{person.name}</span>
              <span className="block break-words text-muted">{person.email}</span>
            </div>
            <ul className="space-y-1">
              {person.permissions.map((permission) => (
                <li key={permission} className="flex items-center justify-between gap-3">
                  <span>{PERMISSION[permission].name}</span>
                  <Button
                    variant="outline"
                    disabled={remove.isPending}
                    aria-label={text.permissions.removeLabel(PERMISSION[permission].name, person.name)}
                    onClick={() => remove.mutate({ email: person.email, permission })}
                  >
                    {text.permissions.remove}
                  </Button>
                </li>
              ))}
            </ul>
          </li>
        ))}
      </ul>
    </section>
  )
}
