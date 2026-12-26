import { Notice } from '@/components/ui/parts'

/** Why the server refused something, in its own words. */
export const Failure = ({ of }: { of: { error: Error | null } }) =>
  of.error ? <Notice tone="danger">{of.error.message}</Notice> : null
