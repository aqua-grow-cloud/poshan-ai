import type { ReactNode } from 'react'
import { createBrowserRouter, type RouteObject } from 'react-router'
import { SessionGate } from '@/features/authentication'
import { CataloguePage } from '@/features/catalogue/CataloguePage'
import { OperatorIngredientPage } from '@/features/catalogue/OperatorIngredientPage'
import { OperatorRecipePage } from '@/features/catalogue/OperatorRecipePage'
import { DashboardPage } from '@/features/dashboard/DashboardPage'
import { FamilyPage } from '@/features/family/FamilyPage'
import { JoinPage } from '@/features/join/JoinPage'
import { OperatorFamilyPage } from '@/features/operator/OperatorFamilyPage'
import { OperatorPage } from '@/features/operator/OperatorPage'
import { PlanPage } from '@/features/plan/PlanPage'
import { ProfilePage } from '@/features/profile/ProfilePage'
import { RecipePage } from '@/features/recipes/RecipePage'
import { RecipesPage } from '@/features/recipes/RecipesPage'
import { NotFoundPage } from './NotFoundPage'

const signedIn = (page: ReactNode) => <SessionGate>{page}</SessionGate>

const routes: RouteObject[] = [
  { path: '/', element: signedIn(<DashboardPage />) },
  { path: '/family', element: signedIn(<FamilyPage />) },
  { path: '/operator', element: signedIn(<OperatorPage />) },
  { path: '/operator/families/:familyId', element: signedIn(<OperatorFamilyPage />) },
  { path: '/operator/catalogue', element: signedIn(<CataloguePage />) },
  { path: '/operator/recipes/:recipeId', element: signedIn(<OperatorRecipePage />) },
  { path: '/operator/ingredients/:ingredientId', element: signedIn(<OperatorIngredientPage />) },
  { path: '/plan', element: signedIn(<PlanPage />) },
  { path: '/profile', element: signedIn(<ProfilePage />) },
  { path: '/recipes', element: signedIn(<RecipesPage />) },
  { path: '/recipes/:recipeId', element: signedIn(<RecipePage />) },
  // Public: a person with a join link has no account yet.
  { path: '/join/:token', element: <JoinPage /> },
  { path: '*', element: <NotFoundPage /> },
]

export function createAppRouter() {
  return createBrowserRouter(routes)
}
