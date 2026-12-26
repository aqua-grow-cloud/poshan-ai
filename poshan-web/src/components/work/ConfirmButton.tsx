import { useState } from 'react'
import { Button } from '@/components/ui/button'
import { commonText } from '@/components/words/commonText'

type ConfirmButtonProps = { label: string; confirm: string; disabled?: boolean; onConfirm: () => void }

/** For steps with consequences: the first click asks, the second one acts. */
export function ConfirmButton({ label, confirm, disabled = false, onConfirm }: ConfirmButtonProps) {
  const [asking, setAsking] = useState(false)
  if (!asking) {
    return (
      <Button variant="outline" disabled={disabled} onClick={() => setAsking(true)}>
        {label}
      </Button>
    )
  }
  return (
    <span className="flex flex-wrap gap-2">
      <Button
        disabled={disabled}
        onClick={() => {
          setAsking(false)
          onConfirm()
        }}
      >
        {confirm}
      </Button>
      <Button variant="outline" onClick={() => setAsking(false)}>
        {commonText.cancel}
      </Button>
    </span>
  )
}
