import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useState } from 'react'
import { Button } from '@/components/ui/button'
import { sessionQueryKey } from '@/features/authentication'
import { reportAllergy, startWeeksKey, subscriptionsKey, type Wishes, weekKey, wishesKey } from './api'
import { card, Notice, TextLink } from '@/components/ui/parts'
import { text } from './text'

const words = text.allergy

export function AllergySection({ wishes }: { wishes: Wishes }) {
  const queryClient = useQueryClient()
  const [asking, setAsking] = useState(false)
  const report = useMutation({
    mutationFn: reportAllergy,
    onSuccess: () => {
      setAsking(false)
      return Promise.all(
        [wishesKey, sessionQueryKey, subscriptionsKey, startWeeksKey, weekKey].map((queryKey) =>
          queryClient.invalidateQueries({ queryKey }),
        ),
      )
    },
  })
  return (
    <section aria-label={words.title} className={`${card} space-y-4`}>
      <h2 className="text-lg font-semibold">{words.title}</h2>
      {report.isSuccess ? <Notice>{words.stopped}</Notice> : null}
      {wishes.noAllergyConfirmed ? (
        <>
          <p className="text-sm">{words.confirmed}</p>
          {asking ? (
            <div className="space-y-3 rounded-md bg-background p-4 text-sm">
              <p>{words.consequence}</p>
              <p className="font-medium">{words.doNotEat}</p>
              {report.isError ? <Notice tone="danger">{report.error.message}</Notice> : null}
              <div className="flex flex-wrap gap-2">
                <Button onClick={() => report.mutate()} disabled={report.isPending}>
                  {words.stop}
                </Button>
                <Button variant="outline" onClick={() => setAsking(false)}>
                  {text.common.cancel}
                </Button>
              </div>
            </div>
          ) : (
            <Button variant="outline" onClick={() => setAsking(true)}>
              {words.report}
            </Button>
          )}
        </>
      ) : (
        <>
          <p className="text-sm">{words.notConfirmed}</p>
          <TextLink to="/start" className="text-sm">
            {words.confirmLink}
          </TextLink>
        </>
      )}
    </section>
  )
}
