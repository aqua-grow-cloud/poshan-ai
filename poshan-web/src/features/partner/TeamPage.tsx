import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Checkbox, Loaded, Notice } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { OrganisationShell } from '@/components/work/OrganisationShell'
import { useAction } from '@/components/work/useAction'
import { ROLE } from '@/components/work/words'
import { moment } from '@/components/words/format'
import { keysOf } from '@/components/words/words'
import { fetchKitchens, type Kitchen, kitchensKey, type MyOrganisation, organisationRoleSchema } from '@/services/api/work'
import {
  type Access,
  type Colleague,
  colleaguesKey,
  fetchColleagues,
  type Invitation,
  invite,
  removeColleague,
  saveAccess,
  withdrawInvitation,
} from './api'
import { text } from './text'

const words = text.team

/** Who works for the organisation and what each person may do. */
export function TeamPage() {
  return <OrganisationShell ownerOnly>{(organisation) => <Team organisation={organisation} />}</OrganisationShell>
}

function Team({ organisation: { id, type } }: { organisation: MyOrganisation }) {
  const team = useQuery({ queryKey: colleaguesKey(id), queryFn: ({ signal }) => fetchColleagues(id, signal) })
  const kitchens = useQuery({ queryKey: kitchensKey(id), queryFn: ({ signal }) => fetchKitchens(id, signal) })
  const showsWork = type !== 'NUTRITIONIST'
  return (
    <>
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <Loaded query={kitchens}>
        {(all) => (
          <Loaded query={team}>
            {({ colleagues, invitations }) => (
              <>
                <div className="grid gap-4 sm:grid-cols-2">
                  {colleagues.map((colleague) => (
                    <Person
                      key={colleague.userId}
                      organisationId={id}
                      colleague={colleague}
                      kitchens={all}
                      showsWork={showsWork}
                    />
                  ))}
                </div>
                {invitations.length > 0 ? <OpenInvitations organisationId={id} invitations={invitations} /> : null}
                <InviteForm organisationId={id} kitchens={all} showsWork={showsWork} />
              </>
            )}
          </Loaded>
        )}
      </Loaded>
    </>
  )
}

type AccessFieldsProps = { access: Access; kitchens: Kitchen[]; onChange: (access: Access) => void }

function AccessFields({ access, kitchens, onChange }: AccessFieldsProps) {
  return (
    <>
      <Checkbox
        label={words.accepts}
        checked={access.mayAcceptWork}
        onChange={(event) => onChange({ ...access, mayAcceptWork: event.target.checked })}
      />
      {kitchens.length > 0 ? (
        <fieldset>
          <legend className="text-sm font-medium">{words.kitchens}</legend>
          {kitchens.map(({ id, name }) => (
            <Checkbox
              key={id}
              label={name}
              checked={access.kitchenIds.includes(id)}
              onChange={(event) =>
                onChange({
                  ...access,
                  kitchenIds: event.target.checked
                    ? [...access.kitchenIds, id]
                    : access.kitchenIds.filter((item) => item !== id),
                })
              }
            />
          ))}
        </fieldset>
      ) : null}
    </>
  )
}

type PersonProps = { organisationId: string; colleague: Colleague; kitchens: Kitchen[]; showsWork: boolean }

function Person({ organisationId, colleague, kitchens, showsWork }: PersonProps) {
  const { userId, displayName, role, hygieneConfirmed } = colleague
  const [access, setAccess] = useState<Access>({
    mayAcceptWork: colleague.mayAcceptWork,
    kitchenIds: colleague.kitchenIds,
  })
  const [asking, setAsking] = useState(false)
  const changes = [colleaguesKey(organisationId)]
  const save = useAction(() => saveAccess(organisationId, userId, access), changes)
  const remove = useAction(() => removeColleague(organisationId, userId), changes)
  return (
    <div role="group" aria-label={displayName} className={`${card} space-y-2`}>
      <h2 className="font-semibold">{displayName}</h2>
      <p className="text-sm text-muted">{ROLE[role]}</p>
      {kitchens.length > 0 ? <p className="text-sm">{hygieneConfirmed ? words.hygiene : words.noHygiene}</p> : null}
      {role === 'OWNER' ? (
        <p className="text-sm text-muted">{words.ownerAll}</p>
      ) : showsWork ? (
        <>
          <AccessFields access={access} kitchens={kitchens} onChange={setAccess} />
          <Button variant="outline" disabled={save.isPending} onClick={() => save.mutate()}>
            {text.save}
          </Button>
          {save.isSuccess ? <Notice>{text.saved}</Notice> : null}
        </>
      ) : null}
      <Failure of={save} />
      {asking ? (
        <div className="flex flex-wrap gap-2">
          <Button disabled={remove.isPending} onClick={() => remove.mutate()}>
            {words.confirmRemove(displayName)}
          </Button>
          <Button variant="outline" onClick={() => setAsking(false)}>
            {words.keep}
          </Button>
        </div>
      ) : (
        <Button variant="outline" className="block" onClick={() => setAsking(true)}>
          {words.remove}
        </Button>
      )}
      <Failure of={remove} />
    </div>
  )
}

function OpenInvitations({ organisationId, invitations }: { organisationId: string; invitations: Invitation[] }) {
  const withdraw = useAction((id: string) => withdrawInvitation(organisationId, id), [colleaguesKey(organisationId)])
  return (
    <section className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.open}</h2>
      <ul className="space-y-2 text-sm">
        {invitations.map(({ id, email, expiresAt }) => (
          <li key={id} className="flex flex-wrap items-center justify-between gap-3">
            <span className="min-w-0 break-words">
              {email} <span className="text-muted">({words.until(moment(expiresAt))})</span>
            </span>
            <Button
              variant="outline"
              aria-label={words.withdrawLabel(email)}
              disabled={withdraw.isPending}
              onClick={() => withdraw.mutate(id)}
            >
              {words.withdraw}
            </Button>
          </li>
        ))}
      </ul>
      <Failure of={withdraw} />
    </section>
  )
}

const NOTHING: Access = { mayAcceptWork: false, kitchenIds: [] }

function InviteForm({ organisationId, kitchens, showsWork }: { organisationId: string; kitchens: Kitchen[]; showsWork: boolean }) {
  const [email, setEmail] = useState('')
  const [role, setRole] = useState<MyOrganisation['role']>('STAFF')
  const [access, setAccess] = useState(NOTHING)
  const send = useAction(
    (body: Parameters<typeof invite>[1]) => invite(organisationId, body),
    [colleaguesKey(organisationId)],
    () => {
      setEmail('')
      setAccess(NOTHING)
    },
  )

  function submit(event: FormEvent) {
    event.preventDefault()
    send.mutate({ email: email.trim(), role, ...(role === 'STAFF' ? access : NOTHING) })
  }

  return (
    <form onSubmit={submit} aria-label={words.invite} className={`${card} max-w-xl space-y-3`}>
      <h2 className="text-lg font-semibold">{words.invite}</h2>
      <Field label={words.email} type="email" required maxLength={254} value={email} onChange={(event) => setEmail(event.target.value)} />
      <SelectField
        label={words.role}
        value={role}
        onChange={(event) => setRole(organisationRoleSchema.parse(event.target.value))}
        options={keysOf(ROLE).reverse().map((key) => [key, ROLE[key]])}
      />
      {role === 'STAFF' && showsWork ? <AccessFields access={access} kitchens={kitchens} onChange={setAccess} /> : null}
      <Failure of={send} />
      {send.isSuccess ? <Notice>{words.sent}</Notice> : null}
      <Button type="submit" disabled={send.isPending}>
        {words.send}
      </Button>
    </form>
  )
}
