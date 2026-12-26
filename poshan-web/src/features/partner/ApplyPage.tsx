import { useQuery, useQueryClient } from '@tanstack/react-query'
import { type FormEvent, useState } from 'react'
import { useNavigate } from 'react-router'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { card, Checkbox, Loaded } from '@/components/ui/parts'
import { Failure } from '@/components/work/Failure'
import { MarketField } from '@/components/work/MarketField'
import { useAction } from '@/components/work/useAction'
import { workKey } from '@/components/work/useWork'
import { ORGANISATION_TYPE } from '@/components/work/words'
import { WorkShell } from '@/components/work/WorkShell'
import { keysOf } from '@/components/words/words'
import { markets } from '@/services/api/markets'
import type { MyOrganisation } from '@/services/api/work'
import { apply } from './api'
import { text } from './text'

export function ApplyPage() {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const [type, setType] = useState<MyOrganisation['type']>('KITCHEN')
  const countries = useQuery(markets)
  const [market, setMarket] = useState('')
  const [name, setName] = useState('')
  const send = useAction(apply, [], (created) => {
    // Forgotten, not only marked as old: the next page must not decide by the answer from before.
    queryClient.removeQueries({ queryKey: workKey })
    void navigate(`/work/${created.id}/${created.type === 'KITCHEN' ? 'kitchens' : 'approval'}`)
  })

  function submit(event: FormEvent) {
    event.preventDefault()
    send.mutate({ market, type, name: name.trim() })
  }

  return (
    <WorkShell>
      <h1 className="text-2xl font-semibold">{text.apply.title}</h1>
      <p className="max-w-2xl text-sm text-muted">{text.apply.intro}</p>
      <form onSubmit={submit} className={`${card} max-w-xl space-y-4`}>
        <fieldset>
          <legend className="text-sm font-medium">{text.apply.type}</legend>
          {keysOf(ORGANISATION_TYPE).map((key) => (
            <Checkbox
              key={key}
              type="radio"
              name="type"
              checked={type === key}
              onChange={() => setType(key)}
              label={
                <>
                  {ORGANISATION_TYPE[key]}
                  <span className="block text-muted">{text.apply.kinds[key]}</span>
                </>
              }
            />
          ))}
        </fieldset>
        <Loaded query={countries}>
          {(known) => <MarketField markets={known} value={market} onChange={setMarket} />}
        </Loaded>
        <Field label={text.apply.name} required maxLength={100} value={name} onChange={(event) => setName(event.target.value)} />
        <Failure of={send} />
        <Button type="submit" size="lg" disabled={send.isPending || market === '' || name.trim() === ''}>
          {text.apply.submit}
        </Button>
      </form>
    </WorkShell>
  )
}
