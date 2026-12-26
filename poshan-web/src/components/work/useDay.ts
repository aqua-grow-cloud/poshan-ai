import { useSearchParams } from 'react-router'
import { isDay, today } from '@/components/words/days'

/** The day in the address, so that a reload or a shared link shows the same one. Today when there is none. */
export function useDay(name = 'day', otherwise: () => string = today) {
  const [params, setParams] = useSearchParams()
  const asked = params.get(name)
  const setDay = (day: string) =>
    setParams((current) => {
      const next = new URLSearchParams(current)
      next.set(name, day)
      return next
    })
  return [isDay(asked) ? asked : otherwise(), setDay] as const
}
