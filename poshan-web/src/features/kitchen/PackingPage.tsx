import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { useNavigate } from 'react-router'
import { useFormats } from '@/components/market/useFormats'
import { card, Loaded, Notice, TextLink } from '@/components/ui/parts'
import { KitchenShell } from '@/components/work/KitchenShell'
import { ScanField } from '@/components/work/ScanField'
import { Stepper } from '@/components/work/Stepper'
import { useDay } from '@/components/work/useDay'
import { weekdayAndDate } from '@/components/words/format'
import { WINDOW } from '@/components/words/words'
import { type Box, boxes } from './api'
import { BOX_STATUS, text } from './text'

const words = text.packing

/** The boxes that are packed on a day, in the order in which they are picked up. */
export function PackingPage() {
  const [asked, setDay] = useDay()
  return (
    <KitchenShell>
      {({ organisation, kitchen, today }) => {
        const day = asked ?? today
        return (
          <>
            <h1 className="text-2xl font-semibold">{words.title}</h1>
            <Stepper label={weekdayAndDate(day)} day={day} days={1} onChange={setDay} />
            <Boxes key={`${kitchen.id} ${day}`} organisationId={organisation.id} kitchenId={kitchen.id} day={day} />
          </>
        )
      }}
    </KitchenShell>
  )
}

function Boxes({ organisationId, kitchenId, day }: { organisationId: string; kitchenId: string; day: string }) {
  const navigate = useNavigate()
  const [unknown, setUnknown] = useState('')
  const list = useQuery(boxes(kitchenId, day))
  const base = `/work/${organisationId}/packing/${day}`
  return (
    <Loaded query={list}>
      {(items) => {
        if (items.length === 0) {
          return <p className="text-sm">{words.none}</p>
        }
        const open = (code: string) => {
          if (items.some((box) => box.code === code)) {
            void navigate(`${base}/${code}`)
          } else {
            setUnknown(code)
          }
        }
        return (
          <>
            <ScanField label={words.scanBox} onScan={open} />
            {unknown ? <Notice tone="danger">{words.unknown(unknown)}</Notice> : null}
            <section className={card}>
              <div className="flex flex-wrap justify-between gap-3">
                <p className="font-medium">
                  {words.done(items.filter((box) => box.status !== 'OPEN' && !box.needsCheck).length, items.length)}
                </p>
                <TextLink to={`/work/${organisationId}/labels/${day}`} className="text-sm">
                  {words.labels}
                </TextLink>
              </div>
              <ul className="mt-2 divide-y divide-border text-sm">
                {items.map((box) => (
                  <Row key={box.code} box={box} to={`${base}/${box.code}`} />
                ))}
              </ul>
            </section>
          </>
        )
      }}
    </Loaded>
  )
}

function Row({ box, to }: { box: Box; to: string }) {
  const { time } = useFormats()
  return (
    <li aria-label={box.code} className="flex flex-wrap justify-between gap-x-4 py-3">
      <span>
        <TextLink to={to} className="font-mono text-base font-medium">
          {box.code}
        </TextLink>{' '}
        {box.firstName}
        <span className="block text-muted">{`${WINDOW[box.window]}, ${words.pickup(time(box.pickupAt))}`}</span>
      </span>
      <span className="sm:text-right">
        {box.needsCheck ? (
          <strong className="text-danger">{words.takeOut}</strong>
        ) : (
          <span className="font-medium">{BOX_STATUS[box.status]}</span>
        )}
        <span className="block text-muted">
          {words.portions(box.meals.filter((meal) => meal.packed).length, box.meals.length)}
        </span>
      </span>
    </li>
  )
}
