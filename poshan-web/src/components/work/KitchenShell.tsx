import { useQuery } from '@tanstack/react-query'
import { type ReactNode, useState } from 'react'
import { useFormats } from '@/components/market/useFormats'
import { SelectField } from '@/components/ui/input'
import { Loaded, Notice, TextLink } from '@/components/ui/parts'
import { fetchKitchens, type Kitchen, kitchensKey, type MyOrganisation } from '@/services/api/work'
import { OrganisationShell } from './OrganisationShell'
import { workText } from './words'

type Place = {
  organisation: MyOrganisation
  kitchen: Kitchen
  /** Where the kitchen is. */
  today: string
}

/** A page of one kitchen. The tablet stays where it is, so it remembers the kitchen that was chosen last. */
export function KitchenShell({ children }: { children: (place: Place) => ReactNode }) {
  return (
    <OrganisationShell type="KITCHEN">
      {(organisation) => (
        <InKitchen key={organisation.id} organisation={organisation}>
          {children}
        </InKitchen>
      )}
    </OrganisationShell>
  )
}

function InKitchen({ organisation, children }: { organisation: MyOrganisation; children: (place: Place) => ReactNode }) {
  const { id, hygieneConfirmed } = organisation
  const { today } = useFormats()
  const storageKey = `poshan.kitchen.${id}`
  const [chosen, setChosen] = useState(() => localStorage.getItem(storageKey))
  const kitchens = useQuery({ queryKey: kitchensKey(id), queryFn: ({ signal }) => fetchKitchens(id, signal) })

  function choose(kitchenId: string) {
    localStorage.setItem(storageKey, kitchenId)
    setChosen(kitchenId)
  }

  return (
    <Loaded query={kitchens}>
      {(items) => {
        const kitchen = items.find((item) => item.id === chosen) ?? items[0]
        if (!kitchen) {
          return <Notice>{workText.noKitchen}</Notice>
        }
        return (
          <>
            {hygieneConfirmed ? null : (
              <Notice tone="danger">
                <p>{workText.hygiene}</p>
                <TextLink to={`/work/${id}`}>{workText.hygieneLink}</TextLink>
              </Notice>
            )}
            {items.length > 1 ? (
              <div className="max-w-xs print:hidden">
                <SelectField
                  label={workText.kitchen}
                  value={kitchen.id}
                  onChange={(event) => choose(event.target.value)}
                  options={items.map((item) => [item.id, item.name])}
                />
              </div>
            ) : null}
            {children({ organisation, kitchen, today: today() })}
          </>
        )
      }}
    </Loaded>
  )
}
