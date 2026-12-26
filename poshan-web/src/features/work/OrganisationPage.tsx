import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { useParams } from 'react-router'
import { Button } from '@/components/ui/button'
import { card, Checkbox, Facts, Loaded, Notice } from '@/components/ui/parts'
import { StatusMessage } from '@/components/ui/status-message'
import { useWork, workKey } from '@/components/work/useWork'
import type { MyOrganisation } from '@/services/api/work'
import { confirmHygiene, fetchTeam, teamKey } from './api'
import { ORGANISATION_TYPE, ROLE, text } from './text'
import { WorkShell } from './WorkShell'

/** The start page of one organisation for the people who work there. */
export function OrganisationPage() {
  const { organisationId } = useParams()
  const work = useWork()
  return (
    <WorkShell>
      <Loaded query={work}>
        {({ organisations }) => {
          const mine = organisations.find((item) => item.id === organisationId)
          return mine ? (
            <Organisation key={mine.id} organisation={mine} />
          ) : (
            <StatusMessage title={text.organisation.notMine} tone="danger" role="alert">
              {text.organisation.notMineHint}
            </StatusMessage>
          )
        }}
      </Loaded>
    </WorkShell>
  )
}

function Organisation({ organisation }: { organisation: MyOrganisation }) {
  const { id, type, name, role, mayAcceptWork, hygieneConfirmed } = organisation
  const team = useQuery({ queryKey: teamKey(id), queryFn: ({ signal }) => fetchTeam(id, signal) })
  const isKitchen = type === 'KITCHEN'
  return (
    <>
      <h1 className="text-2xl font-semibold">{name}</h1>
      {isKitchen && !hygieneConfirmed ? <HygieneConfirmation organisationId={id} /> : null}
      <section aria-label={text.organisation.about} className={card}>
        <Facts
          rows={[
            [text.organisation.type, ORGANISATION_TYPE[type]],
            [text.organisation.role, ROLE[role]],
            ...(type === 'NUTRITIONIST'
              ? []
              : ([[text.organisation.accept, mayAcceptWork ? text.organisation.yes : text.organisation.no]] as const)),
          ]}
        />
      </section>
      <Loaded query={team}>
        {({ kitchens, members }) => (
          <div className="grid gap-6 sm:grid-cols-2">
            {isKitchen ? (
              <section className={`${card} space-y-3`}>
                <h2 className="text-lg font-semibold">{text.organisation.kitchens}</h2>
                {kitchens.length === 0 ? <p className="text-sm text-muted">{text.organisation.noKitchens}</p> : null}
                <ul className="space-y-3 text-sm">
                  {kitchens.map((kitchen) => (
                    <li key={kitchen.id}>
                      <span className="font-medium">{kitchen.name}</span>
                      <span className="block text-muted">
                        {`${kitchen.street} ${kitchen.houseNumber}, ${kitchen.postcode} ${kitchen.city}`}
                      </span>
                    </li>
                  ))}
                </ul>
              </section>
            ) : null}
            <section className={`${card} space-y-3`}>
              <h2 className="text-lg font-semibold">{text.organisation.team}</h2>
              <ul className="space-y-2 text-sm">
                {members.map((member) => (
                  <li key={member.userId} className="flex justify-between gap-3">
                    <span>{member.displayName}</span>
                    <span className="text-muted">{ROLE[member.role]}</span>
                  </li>
                ))}
              </ul>
            </section>
          </div>
        )}
      </Loaded>
    </>
  )
}

function HygieneConfirmation({ organisationId }: { organisationId: string }) {
  const queryClient = useQueryClient()
  const [valid, setValid] = useState(false)
  const confirm = useMutation({
    mutationFn: () => confirmHygiene(organisationId),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: workKey }),
  })
  return (
    <section aria-label={text.organisation.hygiene} className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{text.organisation.hygiene}</h2>
      <p className="text-sm text-muted">{text.organisation.hygieneHint}</p>
      <Checkbox
        label={text.organisation.hygieneCheck}
        checked={valid}
        onChange={(event) => setValid(event.target.checked)}
      />
      <Button disabled={!valid || confirm.isPending} onClick={() => confirm.mutate()}>
        {text.organisation.confirm}
      </Button>
      {confirm.isError ? <Notice tone="danger">{confirm.error.message}</Notice> : null}
    </section>
  )
}
