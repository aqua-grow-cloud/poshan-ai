import { useQuery } from '@tanstack/react-query'
import { useFormats } from '@/components/market/useFormats'
import { card, Loaded, TextLink } from '@/components/ui/parts'
import { KitchenShell } from '@/components/work/KitchenShell'
import { Stepper } from '@/components/work/Stepper'
import { useDay } from '@/components/work/useDay'
import { BATCH_STATUS, workText } from '@/components/work/words'
import { addDays, mondayOf } from '@/components/words/days'
import { weekdayAndDate } from '@/components/words/format'
import { CATEGORY } from '@/components/words/words'
import { type Batch, schedule } from './api'
import { text } from './text'

const words = text.week

/** The accepted work of a week, by the day on which it is cooked. */
export function CookingPage() {
  const [day, setDay] = useDay()
  return (
    <KitchenShell>
      {({ organisation, kitchen, today }) => {
        const monday = mondayOf(day ?? today)
        return (
          <>
            <h1 className="text-2xl font-semibold">{words.title}</h1>
            <Stepper label={workText.weekOf(weekdayAndDate(monday))} day={monday} days={7} onChange={setDay} />
            <Week base={`/work/${organisation.id}/cooking`} kitchenId={kitchen.id} monday={monday} />
          </>
        )
      }}
    </KitchenShell>
  )
}

function Week({ base, kitchenId, monday }: { base: string; kitchenId: string; monday: string }) {
  const week = useQuery(schedule(kitchenId, monday, addDays(monday, 6)))
  return (
    <Loaded query={week}>
      {(batches) => {
        const days = [...new Set(batches.map((batch) => batch.productionDate))].sort()
        return days.length === 0 ? (
          <p className="text-sm">{words.none}</p>
        ) : (
          days.map((day) => (
            <section key={day} aria-label={weekdayAndDate(day)} className={card}>
              <h2 className="text-lg font-semibold">{weekdayAndDate(day)}</h2>
              <ul className="mt-2 divide-y divide-border text-sm">
                {batches
                  .filter((batch) => batch.productionDate === day)
                  .map((batch) => (
                    <Work key={batch.id} to={`${base}/${day}/${batch.id}`} batch={batch} />
                  ))}
              </ul>
            </section>
          ))
        )
      }}
    </Loaded>
  )
}

function Work({ to, batch }: { to: string; batch: Batch }) {
  const { moment } = useFormats()
  return (
    <li className="flex flex-wrap justify-between gap-x-4 gap-y-1 py-3">
      <span>
        <TextLink to={to} className="text-base font-medium">
          {batch.name}
        </TextLink>
        <span className="block text-muted">
          {[CATEGORY[batch.category], text.portions(batch.portions), text.eaten(weekdayAndDate(batch.serviceDate))].join(' · ')}
        </span>
      </span>
      <span className="sm:text-right">
        {batch.held ? (
          <strong className="text-danger">{workText.stopped}</strong>
        ) : (
          <span className="font-medium">{BATCH_STATUS[batch.status]}</span>
        )}
        {batch.changeNote ? <strong className="ml-2 text-danger">{words.changed}</strong> : null}
        <span className="block text-muted">{words.readyBy(moment(batch.readyBy))}</span>
      </span>
    </li>
  )
}
