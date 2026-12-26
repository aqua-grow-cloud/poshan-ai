import { type FormEvent, lazy, Suspense, useEffect, useRef, useState } from 'react'
import { Button } from '@/components/ui/button'
import { Field } from '@/components/ui/input'
import { Notice } from '@/components/ui/parts'
import type CameraPicture from './Camera'
import { workText } from './words'

// Reading pictures needs a library that only people with a camera have to load.
// Without a connection it may not be there; typing still works.
const Camera = lazy<typeof CameraPicture>(() => import('./Camera').catch(() => ({ default: NoCamera })))

function NoCamera({ onRefused }: { onRefused: () => void }) {
  useEffect(onRefused, [onRefused])
  return <></>
}

type ScanFieldProps = { label: string; disabled?: boolean; onScan: (code: string) => void }

/**
 * A code from a hand scanner (it types the code and presses Enter), from the camera, or typed by hand. The field keeps
 * the focus, so that the next scan arrives.
 */
export function ScanField({ label, disabled = false, onScan }: ScanFieldProps) {
  const field = useRef<HTMLInputElement>(null)
  const [value, setValue] = useState('')
  const [camera, setCamera] = useState<'closed' | 'open' | 'refused'>('closed')
  const hasCamera = typeof navigator.mediaDevices?.getUserMedia === 'function'

  function take(text: string) {
    const code = text.trim().toUpperCase()
    if (code) {
      onScan(code)
    }
    setValue('')
  }

  function submit(event: FormEvent) {
    event.preventDefault()
    if (!disabled) {
      take(value)
    }
    field.current?.focus()
  }

  return (
    <div className="space-y-3">
      <form onSubmit={submit} className="flex flex-wrap items-end gap-2">
        <div className="min-w-48 flex-1">
          <Field
            ref={field}
            label={label}
            value={value}
            onChange={(event) => setValue(event.target.value)}
            autoComplete="off"
            autoCapitalize="characters"
            autoCorrect="off"
            spellCheck={false}
            enterKeyHint="done"
            className="h-12 font-mono text-lg uppercase"
          />
        </div>
        <Button type="submit" size="lg" disabled={disabled}>
          {workText.take}
        </Button>
        {hasCamera ? (
          <Button
            variant="outline"
            size="lg"
            onClick={() => setCamera((current) => (current === 'open' ? 'closed' : 'open'))}
          >
            {camera === 'open' ? workText.closeCamera : workText.openCamera}
          </Button>
        ) : null}
      </form>
      {camera === 'open' ? (
        <Suspense fallback={null}>
          <Camera onCode={take} onRefused={() => setCamera('refused')} />
        </Suspense>
      ) : null}
      {camera === 'refused' ? <Notice tone="danger">{workText.noCamera}</Notice> : null}
    </div>
  )
}
