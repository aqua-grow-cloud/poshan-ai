import type { Session } from '@/features/authentication'
import type { Work } from '@/services/api/work'

export const isOperator = (session: Session) => session.roles.includes('PLATFORM_OPERATOR')

/** The operator belongs to the staff area even without permissions: that is where they are given out. */
export const isStaff = (session: Session, work: Work) => isOperator(session) || work.permissions.length > 0

/** Where somebody with work starts; null for a customer. */
export function workStart(session: Session, work: Work): string | null {
  const places = [
    ...(isStaff(session, work) ? ['/staff'] : []),
    ...work.organisations.map((organisation) => `/work/${organisation.id}`),
  ]
  return places.length > 1 ? '/work' : (places[0] ?? null)
}
