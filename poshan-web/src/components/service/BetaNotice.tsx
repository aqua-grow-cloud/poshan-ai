import { useQuery } from '@tanstack/react-query'
import { commonText } from '@/components/words/commonText'
import { installation } from '@/services/api/version'

/** Says on every page that nothing is really sold, for as long as payments are only pretended. */
export function BetaNotice() {
  // The page that says the server cannot be reached shows this too: asking again there would never end.
  const { data } = useQuery({ ...installation, retryOnMount: false })
  return data?.beta ? (
    <p className="bg-primary px-4 py-2 text-center text-sm text-primary-foreground">
      <strong>{commonText.beta}</strong> {commonText.betaHint}
    </p>
  ) : null
}
