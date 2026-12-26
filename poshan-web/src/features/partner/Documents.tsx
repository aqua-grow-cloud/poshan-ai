import type { ReactNode } from 'react'
import { DOCUMENT } from '@/components/work/words'
import { date } from '@/components/words/format'
import { documentPath, type PartnerDocument, type Verification } from './api'
import { text } from './text'

const words = text.approval

type DocumentsProps = { verification: Verification; children?: (document: PartnerDocument) => ReactNode }

export function Documents({ verification, children }: DocumentsProps) {
  if (verification.documents.length === 0) {
    return <p className="text-sm text-muted">{words.noDocuments}</p>
  }
  return (
    <ul className="divide-y divide-border text-sm">
      {verification.documents.map((document) => {
        const until = document.validUntil ?? document.expiresOn
        return (
          <li key={document.id} className="space-y-2 py-2">
            <div className="flex flex-wrap justify-between gap-x-4">
              <span>
                {DOCUMENT[document.type]}:{' '}
                <a
                  href={documentPath(verification.id, document.id)}
                  download
                  className="break-all text-primary underline underline-offset-4 hover:no-underline"
                >
                  {document.fileName}
                </a>
              </span>
              <span className="text-muted">
                {[document.result ? words[document.result] : words.unchecked, until ? words.until(date(until)) : null]
                  .filter(Boolean)
                  .join(', ')}
              </span>
            </div>
            {children?.(document)}
          </li>
        )
      })}
    </ul>
  )
}
