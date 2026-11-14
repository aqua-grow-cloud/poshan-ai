import { Button } from '@/components/ui/button'
import type { ReviewStatus } from '@/services/api/catalogue'

const NEXT: Record<ReviewStatus, { to: ReviewStatus; label: string }[]> = {
  DRAFT: [{ to: 'REVIEWED', label: 'Mark as reviewed' }],
  REVIEWED: [
    { to: 'PUBLISHED', label: 'Publish' },
    { to: 'DRAFT', label: 'Send back to draft' },
  ],
  PUBLISHED: [{ to: 'DRAFT', label: 'Send back to draft' }],
}

const WORDS: Record<ReviewStatus, string> = { DRAFT: 'Draft', REVIEWED: 'Reviewed', PUBLISHED: 'Published' }

export function StatusBadge({ status }: { status: ReviewStatus }) {
  return (
    <span className="rounded-full border border-border bg-background px-2 py-0.5 text-xs font-medium">{WORDS[status]}</span>
  )
}

/** The moves the server allows from this status. The server decides; a refused move shows its reason. */
export function StatusActions({
  status,
  busy,
  onMove,
}: {
  status: ReviewStatus
  busy: boolean
  onMove: (to: ReviewStatus) => void
}) {
  return (
    <div className="flex flex-wrap gap-2">
      {NEXT[status].map((move) => (
        <Button key={move.to} variant={move.to === 'PUBLISHED' ? 'primary' : 'outline'} disabled={busy} onClick={() => onMove(move.to)}>
          {move.label}
        </Button>
      ))}
    </div>
  )
}
