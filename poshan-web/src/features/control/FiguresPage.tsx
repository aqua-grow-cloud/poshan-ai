import { useQuery } from '@tanstack/react-query'
import { useState } from 'react'
import { Button } from '@/components/ui/button'
import { SelectField } from '@/components/ui/input'
import { card, Loaded } from '@/components/ui/parts'
import { AreaWeek } from '@/components/work/AreaWeek'
import { StaffShell } from '@/components/work/StaffShell'
import { STAFF_MEAL_REASON, STAFF_MEAL_STATUS } from '@/components/work/words'
import { addDays } from '@/components/words/days'
import { here, weekdayAndDate } from '@/components/words/format'
import { CATEGORY } from '@/components/words/words'
import { type Figures, fetchFigures, fetchRecords, figuresKey } from './api'
import { asCsv, type Column, COLUMNS, type Counts, deliveredShare, isIn, sum } from './figures'
import { text } from './text'

const words = text.figures
const ALL = ''
const NOBODY = 'none'
const EVERY_MINUTE = 60_000

/** What became of every paid meal of a week (FR-RPT-001). */
export function FiguresPage() {
  return (
    <StaffShell needs="OPERATIONS">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <p className="max-w-2xl text-sm text-muted">{words.intro}</p>
      <AreaWeek start={(today) => today}>
        {(areaId, week) => <Week key={`${areaId}/${week}`} areaId={areaId} week={week} />}
      </AreaWeek>
    </StaffShell>
  )
}

type Chosen = { day: string; column: Column }

function Week({ areaId, week }: { areaId: string; week: string }) {
  const [kitchen, setKitchen] = useState(ALL)
  const [chosen, setChosen] = useState<Chosen | null>(null)
  const figures = useQuery({
    queryKey: [...figuresKey, areaId, week],
    queryFn: ({ signal }) => fetchFigures(areaId, week, addDays(week, 6), signal),
    refetchInterval: EVERY_MINUTE,
  })
  return (
    <Loaded query={figures}>
      {(items) => {
        if (items.length === 0) {
          return <p className="text-sm">{words.none}</p>
        }
        const kitchens = new Map(items.map((item) => [item.kitchenId ?? NOBODY, item.kitchen ?? words.noKitchen]))
        const shown = items.filter((item) => kitchen === ALL || (item.kitchenId ?? NOBODY) === kitchen)
        return (
          <>
            <div className="flex flex-wrap items-end justify-between gap-4">
              <SelectField
                label={words.kitchen}
                value={kitchen}
                onChange={(event) => setKitchen(event.target.value)}
                options={[[ALL, words.allKitchens], ...kitchens]}
              />
              <a
                className="text-sm text-primary underline underline-offset-4"
                download={`figures-${week}.csv`}
                href={`data:text/csv;charset=utf-8,${encodeURIComponent(csvOf(shown))}`}
              >
                {words.download}
              </a>
            </div>
            <Table figures={shown} chosen={chosen} onChoose={setChosen} />
            <p className="text-xs text-muted">
              {`${words.updated(here.time(new Date(figures.dataUpdatedAt).toISOString()))} ${words.rateHint}`}
            </p>
            {chosen ? (
              <Records areaId={areaId} kitchen={kitchen} chosen={chosen} onClose={() => setChosen(null)} />
            ) : null}
          </>
        )
      }}
    </Loaded>
  )
}

const csvOf = (figures: Figures[]) =>
  asCsv([
    [words.day, words.kitchen, ...COLUMNS.map((column) => words.columns[column])],
    ...figures.map((item) => [item.day, item.kitchen ?? words.noKitchen, ...COLUMNS.map((column) => item[column])]),
  ])

type TableProps = { figures: Figures[]; chosen: Chosen | null; onChoose: (chosen: Chosen) => void }

function Table({ figures, chosen, onChoose }: TableProps) {
  const days = [...new Set(figures.map((item) => item.day))]
  return (
    <div className={`${card} overflow-x-auto`}>
      <table className="w-full text-right text-sm tabular-nums">
        <thead>
          <tr className="border-b border-border">
            <th scope="col" className="py-2 pr-3 text-left font-medium">
              {words.day}
            </th>
            {COLUMNS.map((column) => (
              <th key={column} scope="col" className="px-2 py-2 font-medium">
                {words.columns[column]}
              </th>
            ))}
            <th scope="col" className="py-2 pl-3 font-medium">
              {words.rate}
            </th>
          </tr>
        </thead>
        <tbody>
          {days.map((day) => {
            const counts = sum(figures.filter((item) => item.day === day))
            const name = weekdayAndDate(day)
            return (
              <tr key={day} className="border-b border-border">
                <th scope="row" className="whitespace-nowrap py-1 pr-3 text-left font-normal">
                  {name}
                </th>
                {COLUMNS.map((column) => (
                  <td key={column} className="px-2 py-1">
                    {counts[column] === 0 ? (
                      <span className="text-muted">0</span>
                    ) : (
                      <button
                        type="button"
                        aria-label={`${words.records(name, words.columns[column])}: ${counts[column]}`}
                        aria-pressed={chosen?.day === day && chosen.column === column}
                        className="rounded px-1 text-primary underline underline-offset-4 aria-pressed:bg-background aria-pressed:font-semibold"
                        onClick={() => onChoose({ day, column })}
                      >
                        {counts[column]}
                      </button>
                    )}
                  </td>
                ))}
                <Share counts={counts} />
              </tr>
            )
          })}
        </tbody>
        <tfoot>
          <tr className="font-medium">
            <th scope="row" className="py-2 pr-3 text-left font-medium">
              {words.week}
            </th>
            {COLUMNS.map((column) => (
              <td key={column} className="px-2 py-2">
                {sum(figures)[column]}
              </td>
            ))}
            <Share counts={sum(figures)} />
          </tr>
        </tfoot>
      </table>
    </div>
  )
}

function Share({ counts }: { counts: Counts }) {
  const share = deliveredShare(counts)
  return <td className="py-1 pl-3">{share === null ? '–' : `${share} %`}</td>
}

type RecordsProps = { areaId: string; kitchen: string; chosen: Chosen; onClose: () => void }

function Records({ areaId, kitchen, chosen: { day, column }, onClose }: RecordsProps) {
  const records = useQuery({
    queryKey: [...figuresKey, areaId, day, 'meals'],
    queryFn: ({ signal }) => fetchRecords(areaId, day, signal),
    refetchInterval: EVERY_MINUTE,
  })
  const title = words.records(weekdayAndDate(day), words.columns[column])
  return (
    <section aria-label={title} className={`${card} space-y-3`}>
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h2 className="text-lg font-semibold">{title}</h2>
        <Button variant="outline" onClick={onClose}>
          {words.close}
        </Button>
      </div>
      <Loaded query={records}>
        {(meals) => {
          const shown = meals.filter(
            (meal) => isIn(column, meal) && (kitchen === ALL || (meal.kitchenId ?? NOBODY) === kitchen),
          )
          return shown.length === 0 ? (
            <p className="text-sm text-muted">{words.noRecords}</p>
          ) : (
            <ul className="divide-y divide-border text-sm">
              {shown.map((meal) => (
                <li key={meal.id} className="flex flex-wrap justify-between gap-x-4 py-2">
                  <span>
                    {meal.name}
                    <span className="block text-muted">{`${CATEGORY[meal.category]} · ${meal.kitchen ?? words.noKitchen}`}</span>
                  </span>
                  <span className="sm:text-right">
                    {STAFF_MEAL_STATUS[meal.status]}
                    {meal.reason ? <span className="block text-muted">{STAFF_MEAL_REASON[meal.reason]}</span> : null}
                  </span>
                </li>
              ))}
            </ul>
          )
        }}
      </Loaded>
    </section>
  )
}
