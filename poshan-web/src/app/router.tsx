import { createBrowserRouter, type RouteObject } from 'react-router'
import { SessionGate } from '@/features/authentication'
import { DashboardPage } from '@/features/dashboard/DashboardPage'
import { NotFoundPage } from './NotFoundPage'

const routes: RouteObject[] = [
  {
    path: '/',
    element: (
      <SessionGate>
        <DashboardPage />
      </SessionGate>
    ),
  },
  { path: '*', element: <NotFoundPage /> },
]

export function createAppRouter() {
  return createBrowserRouter(routes)
}
