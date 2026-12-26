import { useQuery } from '@tanstack/react-query'
import { SelectField } from '@/components/ui/input'
import { colleagues } from './api'
import { text } from './text'

type DriverSelectProps = { id: string; organisationId: string; value: string; onChange: (driverId: string) => void }

/** Who drives. An empty value is the person who chooses. */
export function DriverSelect({ id, organisationId, value, onChange }: DriverSelectProps) {
  const people = useQuery(colleagues(organisationId))
  return (
    <SelectField
      id={id}
      label={text.who}
      value={value}
      onChange={(event) => onChange(event.target.value)}
      options={[['', text.me], ...(people.data ?? []).map((person) => [person.userId, person.displayName] as const)]}
    />
  )
}
