import { useQuery } from '@tanstack/react-query'
import { Button } from '@/components/ui/button'
import { card, Loaded } from '@/components/ui/parts'
import { KitchenShell } from '@/components/work/KitchenShell'
import { Stepper } from '@/components/work/Stepper'
import { useDay } from '@/components/work/useDay'
import { workText } from '@/components/work/words'
import { addDays, mondayOf } from '@/components/words/days'
import { weekdayAndDate } from '@/components/words/format'
import { shoppingList } from './api'
import { text } from './text'
import { weight } from './weight'

const words = text.shopping

export function ShoppingPage() {
  const [day, setDay] = useDay()
  return (
    <KitchenShell>
      {({ kitchen, today }) => {
        const monday = mondayOf(day ?? today)
        const week = workText.weekOf(weekdayAndDate(monday))
        return (
          <>
            <div>
              <h1 className="text-2xl font-semibold">{words.title}</h1>
              <p className="text-sm text-muted print:hidden">{words.hint}</p>
              <p className="hidden print:block">{`${kitchen.name}, ${week}`}</p>
            </div>
            <Stepper label={week} day={monday} days={7} onChange={setDay} />
            <List kitchenId={kitchen.id} monday={monday} />
          </>
        )
      }}
    </KitchenShell>
  )
}

function List({ kitchenId, monday }: { kitchenId: string; monday: string }) {
  const list = useQuery(shoppingList(kitchenId, monday, addDays(monday, 6)))
  return (
    <Loaded query={list}>
      {(needs) =>
        needs.length === 0 ? (
          <p className="text-sm">{words.none}</p>
        ) : (
          <>
            <table className={`${card} block w-full max-w-lg text-left`}>
              <thead>
                <tr>
                  <th className="w-full py-2 font-medium">{words.ingredient}</th>
                  <th className="py-2 text-right font-medium">{words.amount}</th>
                </tr>
              </thead>
              <tbody>
                {needs.map((need) => (
                  <tr key={need.ingredientId} className="border-t border-border">
                    <td className="py-2">{need.name}</td>
                    <td className="py-2 text-right whitespace-nowrap">{weight(need.gramsWithWaste)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
            <Button className="print:hidden" onClick={() => window.print()}>
              {workText.print}
            </Button>
          </>
        )
      }
    </Loaded>
  )
}
