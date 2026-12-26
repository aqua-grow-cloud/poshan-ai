import { useQuery } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useFormatsOf, useMarkets } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Field, SelectField } from '@/components/ui/input'
import { card, Loaded } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { StaffShell } from '@/components/work/StaffShell'
import { useAction } from '@/components/work/useAction'
import { cents } from '@/components/words/cents'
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

/** Writes the value of a setting; amounts are stored in cents or paise and shown as money. */
function useShown() {
  const formats = useFormatsOf()
  return (value: string, isAmount: boolean, market: string | null | undefined) =>
    isAmount && market ? formats(market).money(Number(value)) : value
}

type Value = 'currentValue' | 'defaultValue'

/** One line where all countries agree, else one for each. An amount always names its country. */
function Values({ setting, of }: { setting: Setting; of: Value }) {
  const markets = useMarkets()
  const shown = useShown()
  const { amount, values } = setting
  if (!amount && new Set(values.map((item) => item[of])).size === 1) {
    return values[0]?.[of]
  }
  return values.map((item) => (
    <span key={item.market} className="block">
      {words.ofMarket(
        markets.find(({ code }) => code === item.market)?.name ?? item.market,
        shown(item[of], amount, item.market),
      )}
    </span>
  ))
}

function Settings() {
  const query = useQuery({ queryKey: settingsKey, queryFn: ({ signal }) => fetchSettings(signal) })
  return (
    <Loaded query={query}>
      {({ settings, changes, areas }) => (
        <>
          <Changes changes={changes} settings={settings} areas={areas} />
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
                    <td className="py-2 pr-4 font-medium">
                      <Values setting={item} of="currentValue" />
                    </td>
                    <td className="py-2 text-muted">
                      <Values setting={item} of="defaultValue" />
                    </td>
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

type ChangesProps = { changes: SettingChange[]; settings: Setting[]; areas: Area[] }

function Changes({ changes, settings, areas }: ChangesProps) {
  const markets = useMarkets()
  const shown = useShown()
  const placeOf = ({ areaId, market }: SettingChange) =>
    areas.find((area) => area.id === areaId)?.name ??
    markets.find(({ code }) => code === market)?.name ??
    words.everywhere
  const change = ({ parameter, previousValue, value, market, effectiveFrom }: SettingChange) => {
    const isAmount = settings.some((item) => item.parameter === parameter && item.amount)
    return words.change(shown(previousValue, isAmount, market), shown(value, isAmount, market), date(effectiveFrom))
  }
  const decide = useAction(
    ({ id, approve }: { id: string; approve: boolean }) => decideChange(id, approve),
    [settingsKey],
  )
  return (
    <section className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.open}</h2>
      {changes.length === 0 ? <p className="text-sm text-muted">{words.nothing}</p> : null}
      <ul className="divide-y divide-border text-sm">
        {changes.map((item) => (
          <li key={item.id} className="flex flex-wrap items-center justify-between gap-3 py-2">
            <span>
              <span className="font-medium">{PARAMETER[item.parameter]}</span>
              <span className="block">{change(item)}</span>
              <span className="block text-muted">
                {`${placeOf(item)} · ${words.by(item.proposedBy)}`}
              </span>
            </span>
            <span className="flex gap-2">
              <Button disabled={decide.isPending} onClick={() => decide.mutate({ id: item.id, approve: true })}>
                {words.approve}
              </Button>
              <Button
                variant="outline"
                disabled={decide.isPending}
                onClick={() => decide.mutate({ id: item.id, approve: false })}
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

const EVERYWHERE = 'everywhere'

function Propose({ settings, areas }: { settings: Setting[]; areas: Area[] }) {
  const markets = useMarkets()
  const formats = useFormatsOf()
  const places = [
    { key: EVERYWHERE, name: words.everywhere, market: null, areaId: null },
    ...markets.map(({ code, name }) => ({ key: code, name, market: code, areaId: null })),
    ...areas.map(({ id, name, market }) => ({ key: id, name, market, areaId: id })),
  ]

  /** What counts today. Empty where countries differ, because then there is no one value to start from. */
  function currentOf(setting: Setting | undefined, market: string | null) {
    const values = new Set(
      setting?.values.filter((item) => market === null || item.market === market).map((item) => item.currentValue),
    )
    const [value = ''] = values.size === 1 ? values : []
    return setting?.amount && value ? (Number(value) / 100).toFixed(2) : value
  }

  const [parameter, setParameter] = useState(settings[0]?.parameter)
  const [placeKey, setPlaceKey] = useState(EVERYWHERE)
  const [value, setValue] = useState(() => currentOf(settings[0], null))
  const [effectiveFrom, setEffectiveFrom] = useState('')
  const propose = useAction(proposeChange, [settingsKey])

  const setting = settings.find((item) => item.parameter === parameter)
  // An amount needs a currency, so it cannot count everywhere.
  const possible = places.filter(({ market }) => market !== null || !setting?.amount)
  const place = possible.find(({ key }) => key === placeKey) ?? possible[0]
  const currency = setting?.amount && place?.market ? formats(place.market).currency : null

  function chooseParameter(next: string) {
    const chosen = settings.find((item) => item.parameter === parameterSchema.parse(next))
    const fits = place?.market || !chosen?.amount ? place : places.find(({ market }) => market !== null)
    setParameter(chosen?.parameter)
    setPlaceKey(fits?.key ?? EVERYWHERE)
    setValue(currentOf(chosen, fits?.market ?? null))
  }

  function choosePlace(key: string) {
    setPlaceKey(key)
    setValue(currentOf(setting, places.find((item) => item.key === key)?.market ?? null))
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    if (parameter && place) {
      propose.mutate({
        parameter,
        // An area knows its country itself.
        market: place.areaId ? null : place.market,
        areaId: place.areaId,
        value: currency ? String(cents(value)) : value.trim(),
        effectiveFrom,
      })
    }
  }

  return (
    <form onSubmit={submit} className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.propose}</h2>
      <div className="grid gap-3 sm:grid-cols-2">
        <SelectField
          label={words.setting}
          value={parameter}
          onChange={(event) => chooseParameter(event.target.value)}
          options={settings.map((item) => [item.parameter, PARAMETER[item.parameter]])}
        />
        <SelectField
          label={words.where}
          value={place?.key}
          onChange={(event) => choosePlace(event.target.value)}
          options={possible.map(({ key, name }) => [key, name] as const)}
        />
        <Field
          label={currency ? words.amount(currency) : words.value}
          {...(currency ? { type: 'number', min: 0, step: '0.01' } : {})}
          required
          value={value}
          onChange={(event) => setValue(event.target.value)}
        />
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
