import { useMutation } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Button } from '@/components/ui/button'
import type { Invitation, IssuedLink } from '@/services/api/families'

export type InvitationActions = {
  create: (label: string) => Promise<IssuedLink>
  renew: (invitationId: string) => Promise<IssuedLink>
  revoke: (invitationId: string) => Promise<void>
}

type InvitationsPanelProps = {
  title: string
  /** What the link is for, in the admin's words: "member" or "family admin". */
  forWhom: string
  invitations: Invitation[]
  actions: InvitationActions
  /** Called after any change so the parent reloads the list. */
  onChanged: () => void
}

const STATE_TEXT: Record<Invitation['state'], string> = {
  PENDING: 'Waiting',
  EXPIRED: 'Expired',
  ACCEPTED: 'Used',
  REVOKED: 'Cancelled',
}

function formatDate(iso: string): string {
  return new Date(iso).toLocaleDateString(undefined, { day: 'numeric', month: 'short', year: 'numeric' })
}

/**
 * Join links of one family: make a new one, get a fresh link for an old one, cancel one. A link's secret is
 * shown only right after it is made, so it is kept here just until the admin has copied it.
 */
export function InvitationsPanel({ title, forWhom, invitations, actions, onChanged }: InvitationsPanelProps) {
  const [label, setLabel] = useState('')
  const [shown, setShown] = useState<{ forLabel: string; url: string } | null>(null)

  const issue = useMutation({
    mutationFn: (work: () => Promise<IssuedLink>) => work(),
    onSuccess: (link) => {
      setShown({ forLabel: link.invitation.label ?? forWhom, url: link.joinUrl })
      setLabel('')
      onChanged()
    },
  })
  const revoke = useMutation({ mutationFn: actions.revoke, onSuccess: onChanged })

  function submit(event: FormEvent) {
    event.preventDefault()
    issue.mutate(() => actions.create(label.trim()))
  }

  const failure = issue.error ?? revoke.error

  return (
    <section className="space-y-4" aria-label={title}>
      <h2 className="text-lg font-semibold">{title}</h2>

      <form onSubmit={submit} className="flex flex-wrap items-end gap-2">
        <div className="space-y-1">
          <label htmlFor="link-label" className="text-sm font-medium">
            Who is this link for? (optional)
          </label>
          <input
            id="link-label"
            value={label}
            maxLength={80}
            onChange={(event) => setLabel(event.target.value)}
            className="h-10 w-64 rounded-md border border-border bg-surface px-3 text-sm"
            placeholder="For example: Priya"
          />
        </div>
        <Button type="submit" disabled={issue.isPending}>
          New {forWhom} link
        </Button>
      </form>

      {shown ? <LinkNotice forLabel={shown.forLabel} url={shown.url} onDone={() => setShown(null)} /> : null}
      {failure ? (
        <p role="alert" className="rounded-md border border-danger/40 p-3 text-sm text-danger">
          {failure.message}
        </p>
      ) : null}

      {invitations.length === 0 ? (
        <p className="text-sm text-muted">No links yet.</p>
      ) : (
        <ul className="divide-y divide-border rounded-xl border border-border bg-surface">
          {invitations.map((invitation) => (
            <li key={invitation.id} className="flex flex-wrap items-center justify-between gap-2 p-3 text-sm">
              <div>
                <p className="font-medium">{invitation.label || 'Unnamed link'}</p>
                <p className="text-xs text-muted">
                  {STATE_TEXT[invitation.state]} · {invitation.state === 'ACCEPTED' ? 'used' : 'valid until'}{' '}
                  {formatDate(invitation.expiresAt)}
                </p>
              </div>
              {invitation.state === 'ACCEPTED' ? null : (
                <div className="flex gap-2">
                  <Button
                    variant="outline"
                    disabled={issue.isPending}
                    onClick={() => issue.mutate(() => actions.renew(invitation.id))}
                  >
                    New link
                  </Button>
                  {invitation.state === 'PENDING' ? (
                    <Button variant="outline" disabled={revoke.isPending} onClick={() => revoke.mutate(invitation.id)}>
                      Cancel
                    </Button>
                  ) : null}
                </div>
              )}
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}

function LinkNotice({ forLabel, url, onDone }: { forLabel: string; url: string; onDone: () => void }) {
  const [copied, setCopied] = useState(false)

  async function copy() {
    try {
      await navigator.clipboard.writeText(url)
      setCopied(true)
    } catch {
      setCopied(false)
    }
  }

  return (
    <div role="status" className="space-y-2 rounded-xl border border-primary/40 bg-surface p-4 text-sm">
      <p className="font-medium">Link for {forLabel}</p>
      <p className="text-muted">
        Send this link yourself, for example in a message. It works once and expires in 7 days. It is shown only now.
      </p>
      <input readOnly value={url} aria-label="Join link" className="h-10 w-full rounded-md border border-border px-3 font-mono text-xs" onFocus={(event) => event.target.select()} />
      <div className="flex gap-2">
        <Button onClick={() => void copy()}>{copied ? 'Copied' : 'Copy link'}</Button>
        <Button variant="outline" onClick={onDone}>
          Done
        </Button>
      </div>
    </div>
  )
}
