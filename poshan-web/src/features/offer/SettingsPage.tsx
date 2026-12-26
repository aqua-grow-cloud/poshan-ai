import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Loaded } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { StaffShell } from '@/components/work/StaffShell'
import { useAction } from '@/components/work/useAction'
import { date } from '@/components/words/format'
import {
  type Area,
  decideChange,
  fetchSettings,
  parameterSchema,
  proposeChange,
  type Setting,
  type SettingChange,
  settingsKey,
} from './api'
import { PARAMETER } from './parameters'
import { text } from './text'

const words = text.settings

/** Everything the business can change without new code. Two people take part in every change. */
export function SettingsPage() {
  return (
    <StaffShell needs="CONFIGURATION">
      <h1 className="text-2xl font-semibold">{words.title}</h1>
      <p className="max-w-2xl text-sm text-muted">{words.intro}</p>
      <Settings />
    </StaffShell>
  )
}

function Settings() {
  const query = useQuery({ queryKey: settingsKey, queryFn: ({ signal }) => fetchSettings(signal) })
  return (
    <Loaded query={query}>
      {({ settings, changes, areas }) => (
        <>
          <Changes changes={changes} areas={areas} />
          <Propose settings={settings} areas={areas} />
          <section className={`${card} overflow-x-auto`}>
            <table className="w-full text-left text-sm">
              <thead>
                <tr>
                  <th className="py-2 pr-4 font-medium">{words.setting}</th>
                  <th className="py-2 pr-4 font-medium">{words.current}</th>
                  <th className="py-2 font-medium">{words.usual}</th>
                </tr>
              </thead>
              <tbody>
                {settings.map((item) => (
                  <tr key={item.parameter} className="border-t border-border">
                    <td className="py-2 pr-4">{PARAMETER[item.parameter]}</td>
                    <td className="py-2 pr-4 font-medium">{item.currentValue}</td>
                    <td className="py-2 text-muted">{item.defaultValue}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </section>
        </>
      )}
    </Loaded>
  )
}

function Changes({ changes, areas }: { changes: SettingChange[]; areas: Area[] }) {
  const decide = useAction(
    ({ id, approve }: { id: string; approve: boolean }) => decideChange(id, approve),
    [settingsKey],
  )
  return (
    <section className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.open}</h2>
      {changes.length === 0 ? <p className="text-sm text-muted">{words.nothing}</p> : null}
      <ul className="divide-y divide-border text-sm">
        {changes.map((change) => (
          <li key={change.id} className="flex flex-wrap items-center justify-between gap-3 py-2">
            <span>
              <span className="font-medium">{PARAMETER[change.parameter]}</span>
              <span className="block">{words.change(change.previousValue, change.value, date(change.effectiveFrom))}</span>
              <span className="block text-muted">
                {`${areas.find((area) => area.id === change.areaId)?.name ?? words.everywhere} · ${words.by(change.proposedBy)}`}
              </span>
            </span>
            <span className="flex gap-2">
              <Button disabled={decide.isPending} onClick={() => decide.mutate({ id: change.id, approve: true })}>
                {words.approve}
              </Button>
              <Button
                variant="outline"
                disabled={decide.isPending}
                onClick={() => decide.mutate({ id: change.id, approve: false })}
              >
                {words.refuse}
              </Button>
            </span>
          </li>
        ))}
      </ul>
      <Failure of={decide} />
    </section>
  )
}

function Propose({ settings, areas }: { settings: Setting[]; areas: Area[] }) {
  const [parameter, setParameter] = useState(settings[0]?.parameter)
  const [areaId, setAreaId] = useState('')
  const [value, setValue] = useState(settings[0]?.currentValue ?? '')
  const [effectiveFrom, setEffectiveFrom] = useState('')
  const propose = useAction(proposeChange, [settingsKey])

  function choose(next: string) {
    const chosen = parameterSchema.parse(next)
    setParameter(chosen)
    setValue(settings.find((item) => item.parameter === chosen)?.currentValue ?? '')
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    if (parameter) {
      propose.mutate({ parameter, areaId: areaId || null, value: value.trim(), effectiveFrom })
    }
  }

  return (
    <form onSubmit={submit} className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.propose}</h2>
      <div className="grid gap-3 sm:grid-cols-2">
        <SelectField
          label={words.setting}
          value={parameter}
          onChange={(event) => choose(event.target.value)}
          options={settings.map((item) => [item.parameter, PARAMETER[item.parameter]])}
        />
        <SelectField
          label={words.area}
          value={areaId}
          onChange={(event) => setAreaId(event.target.value)}
          options={[['', words.everywhere], ...areas.map((area) => [area.id, area.name] as const)]}
        />
        <Field label={words.value} required value={value} onChange={(event) => setValue(event.target.value)} />
        <Field
          label={words.from}
          type="date"
          required
          value={effectiveFrom}
          onChange={(event) => setEffectiveFrom(event.target.value)}
        />
      </div>
      <Failure of={propose} />
      <Button type="submit" disabled={propose.isPending}>
        {words.submit}
      </Button>
    </form>
  )
}
