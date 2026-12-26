import { useQuery } from '@tanstack/react-query'
import type { ReactNode } from 'react'
import { useSearchParams } from 'react-router'
import { useFormatsOf } from '@/components/market/useFormats'
import { MarketScope } from '@/components/market/MarketScope'
import { SelectField } from '@/components/ui/input'
import { Loaded, Notice } from '@/components/ui/parts'
import { addDays, mondayOf } from '@/components/words/days'
import { weekdayAndDate } from '@/components/words/format'
import { areas } from '@/services/api/areas'
import { Stepper } from './Stepper'
import { useDay } from './useDay'
import { workText } from './words'

/** Planning is about the week that comes next. */
const nextMonday = (today: string) => addDays(mondayOf(today), 7)

type AreaWeekProps = {
  /** The week to begin with; the next one unless told otherwise. */
  start?: (today: string) => string
  children: (areaId: string, week: string) => ReactNode
}

/** Chooses an area and a week; both are in the address. */
export function AreaWeek({ start = nextMonday, children }: AreaWeekProps) {
  const [params, setParams] = useSearchParams()
  const [day, setDay] = useDay('week')
  const formats = useFormatsOf()
  const list = useQuery(areas)
  return (
    <Loaded query={list}>
      {(items) => {
        const area = items.find((item) => item.id === params.get('area')) ?? items[0]
        if (!area) {
          return <Notice>{workText.noAreas}</Notice>
        }
        const week = mondayOf(day ?? start(formats(area.market).today()))
        return (
          <MarketScope code={area.market}>
            <div className="flex flex-wrap items-end gap-6">
              <SelectField
                label={workText.area}
                value={area.id}
                onChange={(event) => setParams({ area: event.target.value, week })}
                options={items.map((item) => [item.id, item.name])}
              />
              <Stepper label={workText.weekOf(weekdayAndDate(week))} day={week} days={7} onChange={setDay} />
            </div>
            {children(area.id, week)}
          </MarketScope>
        )
      }}
    </Loaded>
  )
}
