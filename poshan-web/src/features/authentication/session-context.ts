import { createContext } from 'react'
import type { Session } from './api'

export type SessionState =
  | { status: 'loading' }
  | { status: 'error'; retry: () => void }
  | { status: 'signed-out' }
  | { status: 'signed-in'; session: Session }

export const SessionContext = createContext<SessionState | undefined>(undefined)
