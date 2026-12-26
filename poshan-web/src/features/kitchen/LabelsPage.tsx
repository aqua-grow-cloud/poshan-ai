import { useQuery } from '@tanstack/react-query'
import { useParams, useSearchParams } from 'react-router'
import { DietMark } from '@/components/market/DietMark'
import { useAllergens } from '@/components/market/food'
import { useMarket } from '@/components/market/useFormats'
import { Button } from '@/components/ui/button'
import { Facts, Loaded, TextLink } from '@/components/ui/parts'
import { KitchenShell } from '@/components/work/KitchenShell'
import { QrCode } from '@/components/work/QrCode'
import { workText } from '@/components/work/words'
import { date, weekdayAndDate } from '@/components/words/format'
import { listed } from '@/components/words/words'
import { boxes, label, type Label } from './api'
import { text } from './text'

const words = text.labels

/** What has to be on a box by law (BR-23), and a small sticker with a code for every portion. */
export function LabelsPage() {
  const { day = '' } = useParams()
  const [params] = useSearchParams()
  const box = params.get('box')
  return (
    <KitchenShell>
      {({ organisation, kitchen }) => (
        <>
          <div className="space-y-3 print:hidden">
            <TextLink to={`/work/${organisation.id}/packing?day=${day}`} className="text-sm">
              {text.box.back}
            </TextLink>
            <h1 className="text-2xl font-semibold">{words.title}</h1>
            <p className="text-sm text-muted">{words.hint}</p>
            <Button onClick={() => window.print()}>{workText.print}</Button>
          </div>
          {box ? <BoxLabel kitchenId={kitchen.id} code={box} /> : <AllLabels kitchenId={kitchen.id} day={day} />}
        </>
      )}
    </KitchenShell>
  )
}

function AllLabels({ kitchenId, day }: { kitchenId: string; day: string }) {
  const list = useQuery(boxes(kitchenId, day))
  return (
    <Loaded query={list}>
      {(items) =>
        items.length === 0 ? (
          <p className="text-sm">{words.none}</p>
        ) : (
          items.map((box) => <BoxLabel key={box.code} kitchenId={kitchenId} code={box.code} />)
        )
      }
    </Loaded>
  )
}

function BoxLabel({ kitchenId, code }: { kitchenId: string; code: string }) {
  const query = useQuery(label(kitchenId, code))
  return (
    <Loaded query={query}>
      {(data) => (
        <div className="space-y-4 break-after-page">
          <ForBox label={data} />
          <div className="grid grid-cols-2 gap-3 sm:grid-cols-3 print:grid-cols-3">
            {data.meals.map((meal) => (
              <article
                key={meal.code}
                aria-label={words.stickerOf(meal.code)}
                className="flex break-inside-avoid items-center gap-2 border border-dashed border-black bg-white p-2 text-xs text-black"
              >
                <QrCode value={meal.code} className="size-20 shrink-0" />
                <div className="min-w-0">
                  <p className="font-mono text-sm font-bold">{meal.code}</p>
                  <p className="flex items-center gap-1 font-medium">
                    <DietMark diets={meal.diets} className="size-[6mm]" />
                    {meal.name}
                  </p>
                  <p>{data.firstName}</p>
                  <p>{`${words.useBy} ${date(meal.useBy)}`}</p>
                </div>
              </article>
            ))}
          </div>
        </div>
      )}
    </Loaded>
  )
}

function ForBox({ label: data }: { label: Label }) {
  const allergenNames = useAllergens()
  const { foodLicence } = useMarket()
  return (
    <article aria-label={words.labelOf(data.code)} className="space-y-3 border-2 border-black bg-white p-4 text-sm text-black">
      <div className="flex items-start justify-between gap-4">
        <div>
          <p className="font-mono text-2xl font-bold">{data.code}</p>
          <p className="text-xl">{data.firstName}</p>
          <p>{words.eatOn(weekdayAndDate(data.serviceDate))}</p>
          <p>{words.packedOn(date(data.packedOn))}</p>
        </div>
        <QrCode value={data.code} className="size-28 shrink-0" />
      </div>
      {data.meals.map((meal) => (
        <section key={meal.code} className="break-inside-avoid border-t border-black pt-2 [&_dt]:text-black">
          <h2 className="flex items-center gap-2 font-semibold">
            <DietMark diets={meal.diets} className="size-[12mm]" />
            {`${meal.name}, ${words.portion(meal.portionG)}`}
          </h2>
          <Facts
            rows={[
              [words.ingredients, meal.ingredients.join(', ')],
              [words.allergens, <strong key="a">{listed(allergenNames, meal.allergens) || words.noAllergens}</strong>],
              [words.useBy, date(meal.useBy)],
              ...(meal.storage ? ([[words.storage, meal.storage]] as const) : []),
              ...(meal.reheating ? ([[words.reheating, meal.reheating]] as const) : []),
            ]}
          />
        </section>
      ))}
      <div className="border-t border-black pt-2">
        {data.handledInKitchen.length > 0 ? <p>{words.traces(listed(allergenNames, data.handledInKitchen))}</p> : null}
        <p>{data.kitchen}</p>
        <p>{data.kitchenAddress}</p>
        {foodLicence && data.kitchenLicence ? <p>{`${foodLicence.label} ${data.kitchenLicence}`}</p> : null}
        {foodLicence?.own ? <p>{`${words.soldBy}, ${foodLicence.label} ${foodLicence.own}`}</p> : null}
      </div>
    </article>
  )
}
