import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Checkbox, Loaded, TextLink } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { OrganisationShell } from '@/components/work/OrganisationShell'
import { useAction } from '@/components/work/useAction'
import { ALLERGEN, type Allergen, keysOf } from '@/components/words/words'
import { fetchKitchens, kitchensKey } from '@/services/api/work'
import { createKitchen, verificationsKey } from './api'
import { text } from './text'

const words = text.kitchens
const EMPTY = { name: '', street: '', houseNumber: '', postcode: '', city: '', phone: '', facilities: '' }

export function KitchensPage() {
  return (
    <OrganisationShell type="KITCHEN" ownerOnly>
      {({ id }) => (
        <>
          <h1 className="text-2xl font-semibold">{words.title}</h1>
          <Kitchens organisationId={id} />
          <NewKitchen organisationId={id} />
        </>
      )}
    </OrganisationShell>
  )
}

function Kitchens({ organisationId }: { organisationId: string }) {
  const kitchens = useQuery({
    queryKey: kitchensKey(organisationId),
    queryFn: ({ signal }) => fetchKitchens(organisationId, signal),
  })
  return (
    <Loaded query={kitchens}>
      {(items) =>
        items.length === 0 ? (
          <p className="text-sm">{words.none}</p>
        ) : (
          <ul className="grid gap-3 sm:grid-cols-2">
            {items.map((item) => (
              <li key={item.id} className={card}>
                <TextLink to={`/work/${organisationId}/kitchens/${item.id}`} className="font-medium">
                  {item.name}
                </TextLink>
                <p className="text-sm text-muted">{`${item.street} ${item.houseNumber}, ${item.postcode} ${item.city}`}</p>
              </li>
            ))}
          </ul>
        )
      }
    </Loaded>
  )
}

function NewKitchen({ organisationId }: { organisationId: string }) {
  const [values, setValues] = useState(EMPTY)
  const [allergens, setAllergens] = useState<Allergen[]>([])
  const create = useAction(
    (body: Parameters<typeof createKitchen>[1]) => createKitchen(organisationId, body),
    [kitchensKey(organisationId), verificationsKey(organisationId)],
    () => {
      setValues(EMPTY)
      setAllergens([])
    },
  )
  const field = (key: keyof typeof EMPTY, maxLength: number) => ({
    label: words[key],
    maxLength,
    value: values[key],
    onChange: (event: { target: { value: string } }) => setValues({ ...values, [key]: event.target.value }),
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    create.mutate({ ...values, facilities: values.facilities.trim() || null, allergens })
  }

  return (
    <form onSubmit={submit} aria-label={words.add} className={`${card} max-w-xl space-y-4`}>
      <h2 className="text-lg font-semibold">{words.add}</h2>
      <Field {...field('name', 100)} required />
      <div className="grid grid-cols-[1fr_6rem] gap-3">
        <Field {...field('street', 120)} required />
        <Field {...field('houseNumber', 20)} required />
      </div>
      <div className="grid grid-cols-[7rem_1fr] gap-3">
        <Field {...field('postcode', 10)} required inputMode="numeric" />
        <Field {...field('city', 80)} required />
      </div>
      <Field {...field('phone', 30)} required type="tel" />
      <Field {...field('facilities', 1000)} />
      <fieldset>
        <legend className="text-sm font-medium">{words.allergens}</legend>
        <div className="grid sm:grid-cols-2">
          {keysOf(ALLERGEN).map((key) => (
            <Checkbox
              key={key}
              label={ALLERGEN[key]}
              checked={allergens.includes(key)}
              onChange={() =>
                setAllergens(allergens.includes(key) ? allergens.filter((item) => item !== key) : [...allergens, key])
              }
            />
          ))}
        </div>
      </fieldset>
      <p className="text-sm text-muted">{words.next}</p>
      <Failure of={create} />
      <Button type="submit" disabled={create.isPending}>
        {words.submit}
      </Button>
    </form>
  )
}
