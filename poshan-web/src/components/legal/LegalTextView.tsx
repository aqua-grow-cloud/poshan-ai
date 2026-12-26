import type { ReactNode } from 'react'
import { Notice } from '@/components/ui/parts'
import type { LegalText } from '@/services/api/legal'
import { legalWords as words } from './words'

type Block = { kind: 'heading' | 'text' | 'list'; lines: string[] }

/** Every line is a paragraph; "# " begins a heading and "- " a point of a list. */
function blocksOf(text: string) {
  const blocks: Block[] = []
  for (const line of text.split('\n').filter((candidate) => candidate.trim() !== '')) {
    const last = blocks.at(-1)
    if (line.startsWith('- ') && last?.kind === 'list') {
      last.lines.push(line.slice(2))
    } else if (line.startsWith('- ')) {
      blocks.push({ kind: 'list', lines: [line.slice(2)] })
    } else if (line.startsWith('# ')) {
      blocks.push({ kind: 'heading', lines: [line.slice(2)] })
    } else {
      blocks.push({ kind: 'text', lines: [line] })
    }
  }
  return blocks
}

type LegalTextViewProps = { text: LegalText; heading?: 'h2' | 'h4' }

/** A legal text as the server keeps it. A draft says so before its first word. */
export function LegalTextView({ text, heading: Heading = 'h2' }: LegalTextViewProps) {
  const show = ({ kind, lines }: Block): ReactNode =>
    kind === 'heading' ? (
      <Heading className="pt-2 font-semibold">{lines[0]}</Heading>
    ) : kind === 'list' ? (
      <ul className="list-disc space-y-1 pl-5">
        {lines.map((line) => (
          <li key={line}>{line}</li>
        ))}
      </ul>
    ) : (
      <p>{lines[0]}</p>
    )
  return (
    <div className="space-y-3">
      {text.draft ? (
        <Notice>
          <p>
            <strong>{words.draft}</strong> {words.draftHint}
          </p>
        </Notice>
      ) : null}
      {blocksOf(text.text).map((block, index) => (
        // The text never changes while it is shown, so its order is a safe key.
        <div key={index}>{show(block)}</div>
      ))}
      <p className="text-sm text-muted">{words.version(text.version)}</p>
    </div>
  )
}
