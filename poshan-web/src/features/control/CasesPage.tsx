import { useQuery } from '@tanstack/react-query'
import { card, Loaded, TextLink } from '@/components/ui/parts'
import { StaffShell } from '@/components/work/StaffShell'
import { casesKey, fetchCases } from './api'
import { CASE_KIND, text } from './text'

const words = text.cases

/** The queue of everything that threatens a paid meal. */
export function CasesPage() {
  return (
    <StaffShell needs="OPERATIONS">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <p className="max-w-2xl text-sm text-muted">{words.intro}</p>
      <Queue />
    </StaffShell>
  )
}

function Queue() {
  const cases = useQuery({
    queryKey: casesKey,
    queryFn: ({ signal }) => fetchCases(signal),
    // New cases appear without a reload, and the time that is left stays right.
    refetchInterval: 30_000,
  })
  return (
    <Loaded query={cases}>
      {(items) =>
        items.length === 0 ? (
          <p className="text-sm">{words.none}</p>
        ) : (
          <ul className={`${card} divide-y divide-border text-sm`}>
            {items.map((item) => (
              <li key={item.id} className="flex flex-wrap justify-between gap-x-6 gap-y-1 py-3">
                <div className="min-w-0 flex-1 basis-72">
                  <TextLink to={`/staff/cases/${item.id}`} className="font-medium">
                    {CASE_KIND[item.kind]}
                  </TextLink>
                  <p>{item.cause}</p>
                  <p className="text-muted">{words.meals(item.unsettledMeals, item.meals)}</p>
                </div>
                <div className="sm:text-right">
                  <p className={item.minutesLeft < 120 ? 'font-medium text-danger' : 'font-medium'}>
                    {words.left(item.minutesLeft)}
                  </p>
                  {item.critical ? <p className="font-medium text-danger">{words.critical}</p> : null}
                  <p className="text-muted">{item.owner ? words.takenBy(item.owner) : words.nobody}</p>
                </div>
              </li>
            ))}
          </ul>
        )
      }
    </Loaded>
  )
}
