import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { useSearchParams } from 'react-router'
import { SelectField } from '@/components/ui/input'
import { Loaded, Notice } from '@/components/ui/parts'
import { Stepper } from '@/components/work/Stepper'
import { useDay } from '@/components/work/useDay'
import { workText } from '@/components/work/words'
import { addDays, mondayOf, today } from '@/components/words/days'
import { weekdayAndDate } from '@/components/words/format'
import { areas } from './api'
import { text } from './text'

/** Planning is about the week that comes next. */
const nextMonday = () => addDays(mondayOf(today()), 7)

/** Chooses an area and a week; both are in the address. */
export function AreaWeek({ children }: { children: (areaId: string, week: string) => ReactNode }) {
  const [params, setParams] = useSearchParams()
  const [day, setDay] = useDay('week', nextMonday)
  const week = mondayOf(day)
  const list = useQuery(areas)
  return (
    <Loaded query={list}>
      {(items) => {
        const area = items.find((item) => item.id === params.get('area')) ?? items[0]
        if (!area) {
          return <Notice>{text.noAreas}</Notice>
        }
        return (
          <>
            <div className="flex flex-wrap items-end gap-6">
              <SelectField
                label={text.area}
                value={area.id}
                onChange={(event) => setParams({ area: event.target.value, week })}
                options={items.map((item) => [item.id, item.name])}
              />
              <Stepper label={workText.weekOf(weekdayAndDate(week))} day={week} days={7} onChange={setDay} />
            </div>
            {children(area.id, week)}
          </>
        )
      }}
    </Loaded>
  )
}
