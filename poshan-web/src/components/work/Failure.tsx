import { Notice } from '@/components/ui/parts'
import { commonText } from '@/components/words/commonText'
import { ApiError } from '@/services/api/client'

/** Why the server refused something, in its own words, or that it could not be reached. */
export const Failure = ({ of }: { of: { error: Error | null } }) =>
  of.error ? <Notice tone="danger">{of.error instanceof ApiError ? of.error.message : commonText.failedHint}</Notice> : null
