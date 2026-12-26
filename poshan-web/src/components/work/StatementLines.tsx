import { useFormats } from '@/components/market/useFormats'
import type { Statement } from '@/services/api/pay'
import { EARNING_KIND } from './words'

/** What a statement is made of: equal pieces of work together. */
export function StatementLines({ statement }: { statement: Statement }) {
  const { money } = useFormats(statement.market)
  return (
    <ul className="divide-y divide-border text-sm">
      {statement.lines.map((line, index) => (
        <li key={index} className="flex justify-between gap-4 py-2">
          <span>
            {line.description}
            <span className="block text-muted">{`${EARNING_KIND[line.kind]} · ${line.quantity} × ${money(line.unitCents)}`}</span>
          </span>
          <span className="font-medium tabular-nums">{money(line.totalCents)}</span>
        </li>
      ))}
    </ul>
  )
}
