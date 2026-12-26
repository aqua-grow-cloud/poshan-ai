import { Button } from '@/components/ui/button'
import { addDays } from '@/components/words/days'
import { workText } from './words'

type StepperProps = { label: string; day: string; days: 1 | 7; onChange: (day: string) => void }

/** Goes to the day or week before and after. */
export function Stepper({ label, day, days, onChange }: StepperProps) {
  const isWeek = days === 7
  return (
    <div className="flex flex-wrap items-center gap-3 print:hidden">
      <Button variant="outline" onClick={() => onChange(addDays(day, -days))}>
        {isWeek ? workText.lastWeek : workText.dayBefore}
      </Button>
      <span className="font-medium">{label}</span>
      <Button variant="outline" onClick={() => onChange(addDays(day, days))}>
        {isWeek ? workText.nextWeek : workText.dayAfter}
      </Button>
    </div>
  )
}
