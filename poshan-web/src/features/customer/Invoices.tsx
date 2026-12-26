import { useQuery } from '@tanstack/react-query'
import { useParams } from 'react-router'
import { useFormats, useFormatsOf, useMarket } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { fetchInvoices, type Invoice, invoicesKey } from './api'
import { CustomerShell } from './CustomerShell'
import { card, Facts, Loaded, TextLink } from '@/components/ui/parts'
import { text } from './text'

const words = text.invoices
const useInvoices = () => useQuery({ queryKey: invoicesKey, queryFn: ({ signal }) => fetchInvoices(signal) })
const nameOf = (invoice: Invoice) => `${words.kind[invoice.kind]} ${invoice.number}`

export function InvoiceList() {
  const formats = useFormatsOf()
  const invoices = useInvoices()
  return (
    <section aria-label={words.title} className={`${card} space-y-3`}>
      <h2 className="text-lg font-semibold">{words.title}</h2>
      <Loaded query={invoices}>
        {(all) =>
          all.length === 0 ? (
            <p className="text-sm text-muted">{words.none}</p>
          ) : (
            <ul className="divide-y divide-border">
              {all.map((invoice) => (
                <li key={invoice.id} className="flex flex-wrap justify-between gap-x-4 gap-y-1 py-3 text-sm">
                  <TextLink to={`/subscription/invoices/${invoice.id}`}>{nameOf(invoice)}</TextLink>
                  <span>
                    <span className="text-muted">{formats(invoice.market).dayOf(invoice.issuedAt)}</span>{' '}
                    {formats(invoice.market).money(invoice.totalCents)}
                  </span>
                </li>
              ))}
            </ul>
          )
        }
      </Loaded>
    </section>
  )
}

export function InvoicePage() {
  const { invoiceId } = useParams()
  const invoices = useInvoices()
  return (
    <CustomerShell>
      <Loaded query={invoices}>
        {(all) => {
          const invoice = all.find((item) => item.id === invoiceId)
          return invoice ? <InvoiceDetail invoice={invoice} /> : <p>{words.unknown}</p>
        }}
      </Loaded>
    </CustomerShell>
  )
}

function InvoiceDetail({ invoice }: { invoice: Invoice }) {
  const { dayOf, money } = useFormats(invoice.market)
  const { taxName } = useMarket(invoice.market)
  const { corrects, place, serviceCode, note } = invoice
  return (
    <article className="max-w-2xl space-y-6">
      <h1 className="text-2xl font-semibold">{nameOf(invoice)}</h1>
      <Facts
        rows={[
          [words.date, dayOf(invoice.issuedAt)],
          [words.seller, invoice.seller],
          [words.recipient, invoice.recipient],
          ...(corrects ? [[words.corrects, words.correctsOf(corrects.number, dayOf(corrects.issuedAt))] as const] : []),
          ...(place ? [[words.place, place] as const] : []),
          ...(serviceCode ? [[words.serviceCode, serviceCode] as const] : []),
        ]}
      />
      <table className="w-full text-sm">
        <thead>
          <tr className="text-left text-muted">
            <th scope="col" className="py-2 font-normal">
              {words.item}
            </th>
            <th scope="col" className="py-2 font-normal">
              {taxName}
            </th>
            <th scope="col" className="py-2 text-right font-normal">
              {words.amount}
            </th>
          </tr>
        </thead>
        <tbody>
          {invoice.lines.map((line, index) => (
            // Two lines can be the same meal at the same price; an invoice never changes, so the place is a good key.
            <tr key={index} className="border-t border-border">
              <td className="py-2 pr-2">{line.description}</td>
              <td className="py-2 pr-2 whitespace-nowrap">{line.taxPercent} %</td>
              <td className="py-2 text-right">{money(line.amountCents)}</td>
            </tr>
          ))}
        </tbody>
        <tfoot>
          <tr className="border-t-2 border-border font-semibold">
            <th scope="row" colSpan={2} className="py-2 text-left">
              {words.total}
            </th>
            <td className="py-2 text-right">{money(invoice.totalCents)}</td>
          </tr>
        </tfoot>
      </table>
      <section aria-label={words.taxes} className="space-y-2">
        <h2 className="text-sm font-semibold">{words.taxes}</h2>
        <Facts
          rows={invoice.taxes.flatMap((tax) => [
            [words.net(tax.taxPercent), money(tax.grossCents - tax.taxCents)] as const,
            ...tax.shares.map((share) => [`${share.percent} % ${share.name}`, money(share.cents)] as const),
          ])}
        />
      </section>
      {note ? <p className="text-sm">{note}</p> : null}
      <Button variant="outline" className="print:hidden" onClick={() => globalThis.print()}>
        {words.print}
      </Button>
    </article>
  )
}
