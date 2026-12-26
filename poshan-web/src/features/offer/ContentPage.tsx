import { useQuery } from '@tanstack/react-query'
import { card, Loaded, TextLink } from '@/components/ui/parts'
import { StaffShell } from '@/components/work/StaffShell'
import { here } from '@/components/words/format'
import { contentKey, fetchContent, type ReviewItem } from './api'
import { text } from './text'

const words = text.content

/** What nutritionists want to publish, the oldest first. */
export function ContentPage() {
  return (
    <StaffShell needs="CONTENT_REVIEW">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <Lists />
    </StaffShell>
  )
}

function Lists() {
  const content = useQuery({ queryKey: contentKey, queryFn: ({ signal }) => fetchContent(signal) })
  return (
    <Loaded query={content}>
      {({ queue, changed }) => (
        <>
          <section className={`${card} space-y-3`}>
            <h2 className="text-lg font-semibold">{words.waiting}</h2>
            {queue.length === 0 ? <p className="text-sm text-muted">{words.nothing}</p> : <Items items={queue} />}
          </section>
          {changed.length > 0 ? (
            <section className={`${card} space-y-3`}>
              <h2 className="text-lg font-semibold">{words.changed}</h2>
              <Items items={changed} />
            </section>
          ) : null}
        </>
      )}
    </Loaded>
  )
}

const Items = ({ items }: { items: ReviewItem[] }) => (
  <ul className="divide-y divide-border text-sm">
    {items.map(({ kind, id, title, author, submittedAt, overdue }) => (
      <li key={id} className="flex flex-wrap justify-between gap-x-4 py-2">
        <span>
          <TextLink to={`/staff/content/${kind}/${id}`} className="font-medium">
            {title}
          </TextLink>
          <span className="block text-muted">{`${words.kind[kind]} · ${author.name}`}</span>
        </span>
        <span className="text-muted sm:text-right">
          {words.since(here.dayOf(submittedAt))}
          {overdue ? <span className="block font-medium text-danger">{words.overdue}</span> : null}
        </span>
      </li>
    ))}
  </ul>
)
