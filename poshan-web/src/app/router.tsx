import type { ReactNode } from 'react'
import { createBrowserRouter, type RouteObject } from 'react-router'
import { SessionGate } from '@/features/authentication'
import { DashboardPage } from '@/features/dashboard/DashboardPage'
import { FamilyPage } from '@/features/family/FamilyPage'
import { JoinPage } from '@/features/join/JoinPage'
import { OperatorFamilyPage } from '@/features/operator/OperatorFamilyPage'
import { OperatorPage } from '@/features/operator/OperatorPage'
import { NotFoundPage } from './NotFoundPage'

const signedIn = (page: ReactNode) => <SessionGate>{page}</SessionGate>

const routes: RouteObject[] = [
  { path: '/', element: signedIn(<DashboardPage />) },
  { path: '/family', element: signedIn(<FamilyPage />) },
  { path: '/operator', element: signedIn(<OperatorPage />) },
  { path: '/operator/families/:familyId', element: signedIn(<OperatorFamilyPage />) },
  // Public: a person with a join link has no account yet.
  { path: '/join/:token', element: <JoinPage /> },
  { path: '*', element: <NotFoundPage /> },
]

export function createAppRouter() {
  return createBrowserRouter(routes)
}
