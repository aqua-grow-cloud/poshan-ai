import type { ReactNode } from 'react'
import { useFormatsOf } from '@/components/market/useFormats'
import { weekdayAndDate } from '@/components/words/format'
import type { Earning } from '@/services/api/pay'
import { EARNING_KIND, workText } from './words'

type EarningListProps = {
  earnings: Earning[]
  /** What can be done about a line, below it. */
  children?: (earning: Earning) => ReactNode
}

/** Pieces of work one by one, with what was said about them. */
export function EarningList({ earnings, children }: EarningListProps) {
  const formats = useFormatsOf()
  return (
    <ul className="divide-y divide-border text-sm">
      {earnings.map((earning) => (
        <li key={earning.id} className="space-y-2 py-2">
          <div className="flex justify-between gap-4">
            <span>
              {earning.description}
              <span className="block text-muted">{`${EARNING_KIND[earning.kind]} · ${weekdayAndDate(earning.day)}`}</span>
              {earning.dispute ? (
                <span className="block">{`${earning.status === 'DISPUTED' ? workText.disputed : workText.wasDisputed}: ${earning.dispute}`}</span>
              ) : null}
              {earning.answer ? <span className="block">{`${workText.answered}: ${earning.answer}`}</span> : null}
            </span>
            <span className="font-medium tabular-nums">{formats(earning.market).money(earning.amountCents)}</span>
          </div>
          {children?.(earning)}
        </li>
      ))}
    </ul>
  )
}
