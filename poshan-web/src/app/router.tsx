import type { ReactNode } from 'react'
import { AuditPage } from '@/features/control/AuditPage'
import { CasePage } from '@/features/control/CasePage'
import { CasesPage } from '@/features/control/CasesPage'
import { FiguresPage } from '@/features/control/FiguresPage'
import { PartnerPayPage } from '@/features/control/PartnerPayPage'
import { RecallPage } from '@/features/control/RecallPage'
import { RefundsPage } from '@/features/control/RefundsPage'
import { SupportPage } from '@/features/control/SupportPage'
import { PayPage } from '@/features/partner/PayPage'
import { createBrowserRouter, Navigate, type RouteObject } from 'react-router'
import { SessionGate } from '@/features/authentication'
import { ServiceGate } from '@/components/service/ServiceGate'
import { AccountProfilePage } from '@/features/account/AccountProfilePage'
import { OperatorAttributesPage } from '@/features/catalogue/OperatorAttributesPage'
import { OperatorCategoriesPage } from '@/features/catalogue/OperatorCategoriesPage'
import { CataloguePage } from '@/features/catalogue/CataloguePage'
import { OperatorIngredientPage } from '@/features/catalogue/OperatorIngredientPage'
import { OperatorRecipePage } from '@/features/catalogue/OperatorRecipePage'
import { CustomerAccountPage } from '@/features/customer/CustomerAccountPage'
import { PleaseSignInPage } from '@/features/customer/PleaseSignInPage'
import { DiscoverPage } from '@/features/customer/DiscoverPage'
import { CancelPage, CancelReceiptPage } from '@/features/customer/CancelPage'
import { InvoicePage } from '@/features/customer/Invoices'
import { CustomerMealPage } from '@/features/customer/MealPage'
import { CustomerMealsPage } from '@/features/customer/MealsPage'
import { CustomerPlanPage } from '@/features/customer/PlanPage'
import { SignUpPage } from '@/features/customer/SignUpPage'
import { StartPage } from '@/features/customer/StartPage'
import { SubscribePage } from '@/features/customer/SubscribePage'
import { SubscriptionPage } from '@/features/customer/SubscriptionPage'
import { CompanyPage, PrivacyPage, TermsPage } from '@/features/customer/LegalPages'
import { TestBankPage } from '@/features/customer/TestBankPage'
import { VerifyEmailPage } from '@/features/customer/VerifyEmailPage'
import { WeekPage } from '@/features/customer/WeekPage'
import { DashboardPage } from '@/features/dashboard/DashboardPage'
import { FamilyPage } from '@/features/family/FamilyPage'
import { JoinPage } from '@/features/join/JoinPage'
import { OperatorFamilyPage } from '@/features/operator/OperatorFamilyPage'
import { OperatorPage } from '@/features/operator/OperatorPage'
import { PlanPage } from '@/features/plan/PlanPage'
import { ProfilePage } from '@/features/profile/ProfilePage'
import { RecipePage } from '@/features/recipes/RecipePage'
import { RecipesPage } from '@/features/recipes/RecipesPage'
import { AreasPage as OfferAreasPage } from '@/features/offer/AreasPage'
import { ContentPage } from '@/features/offer/ContentPage'
import { ReviewPage } from '@/features/offer/ReviewPage'
import { MealsPage as OfferMealsPage } from '@/features/offer/MealsPage'
import { RatesPage } from '@/features/offer/RatesPage'
import { SettingsPage } from '@/features/offer/SettingsPage'
import { ProposalsPage } from '@/features/kitchen/ProposalsPage'
import { CookingPage } from '@/features/kitchen/CookingPage'
import { BatchPage } from '@/features/kitchen/BatchPage'
import { ShoppingPage } from '@/features/kitchen/ShoppingPage'
import { AllocationPage } from '@/features/planning/AllocationPage'
import { PackingPage } from '@/features/kitchen/PackingPage'
import { BoxPage } from '@/features/kitchen/BoxPage'
import { LabelsPage } from '@/features/kitchen/LabelsPage'
import { HandoverPage } from '@/features/kitchen/HandoverPage'
import { RunsPage as PlannedRunsPage } from '@/features/planning/RunsPage'
import { OffersPage } from '@/features/delivery/OffersPage'
import { RunsPage } from '@/features/delivery/RunsPage'
import { RunPage } from '@/features/delivery/RunPage'
import { StopPage } from '@/features/delivery/StopPage'
import { ApplyPage } from '@/features/partner/ApplyPage'
import { ApprovalPage } from '@/features/partner/ApprovalPage'
import { KitchenSetupPage } from '@/features/partner/KitchenSetupPage'
import { KitchensPage } from '@/features/partner/KitchensPage'
import { PartnerChecksPage } from '@/features/partner/PartnerChecksPage'
import { TeamPage } from '@/features/partner/TeamPage'
import { TimesPage } from '@/features/partner/TimesPage'
import { AreasPage } from '@/features/work/AreasPage'
import { InvitationPage } from '@/features/work/InvitationPage'
import { OrganisationPage } from '@/features/work/OrganisationPage'
import { StaffPage } from '@/features/work/StaffPage'
import { StaffPermissionsPage } from '@/features/work/StaffPermissionsPage'
import { CommercialStart } from './CommercialStart'
import { NotFoundPage } from './NotFoundPage'

const signedIn = (page: ReactNode) => <SessionGate>{page}</SessionGate>

/** A customer screen: it exists only where the commercial service is switched on. */
const commercial = (page: ReactNode, family: ReactNode = <NotFoundPage />) => (
  <ServiceGate commercial={page} family={family} />
)
const customer = (page: ReactNode) => <SessionGate signedOut={<PleaseSignInPage />}>{page}</SessionGate>

const routes: RouteObject[] = [
  { path: '/', element: commercial(<CommercialStart />, signedIn(<DashboardPage />)) },
  { path: '/account', element: commercial(customer(<CustomerAccountPage />), signedIn(<AccountProfilePage />)) },
  { path: '/account/family', element: signedIn(<FamilyPage />) },
  { path: '/account/food', element: signedIn(<ProfilePage />) },
  { path: '/family', element: <Navigate to="/account/family" replace /> },
  { path: '/operator', element: signedIn(<OperatorPage />) },
  { path: '/operator/families/:familyId', element: signedIn(<OperatorFamilyPage />) },
  { path: '/operator/catalogue', element: signedIn(<CataloguePage />) },
  { path: '/operator/catalogue/attributes', element: signedIn(<OperatorAttributesPage />) },
  { path: '/operator/catalogue/categories', element: signedIn(<OperatorCategoriesPage />) },
  { path: '/operator/recipes/:recipeId', element: signedIn(<OperatorRecipePage />) },
  { path: '/operator/ingredients/:ingredientId', element: signedIn(<OperatorIngredientPage />) },
  { path: '/plan', element: signedIn(<PlanPage />) },
  { path: '/profile', element: <Navigate to="/account/food" replace /> },
  { path: '/recipes', element: signedIn(<RecipesPage />) },
  { path: '/recipes/:recipeId', element: signedIn(<RecipePage />) },
  { path: '/discover', element: commercial(<DiscoverPage />) },
  { path: '/discover/meals', element: commercial(<CustomerMealsPage />) },
  { path: '/discover/meals/:mealId', element: commercial(<CustomerMealPage />) },
  { path: '/discover/plans/:planId', element: commercial(<CustomerPlanPage />) },
  { path: '/sign-up', element: commercial(<SignUpPage />) },
  { path: '/terms', element: commercial(<TermsPage />) },
  { path: '/privacy', element: commercial(<PrivacyPage />) },
  { path: '/company', element: commercial(<CompanyPage />) },
  { path: '/verify-email', element: commercial(<VerifyEmailPage />) },
  { path: '/start', element: commercial(customer(<StartPage />)) },
  { path: '/subscribe', element: commercial(customer(<SubscribePage />)) },
  { path: '/test-bank', element: commercial(customer(<TestBankPage />)) },
  { path: '/subscription/invoices/:invoiceId', element: commercial(customer(<InvoicePage />)) },
  { path: '/cancel', element: commercial(<CancelPage />) },
  { path: '/cancel/:cancellationId', element: commercial(<CancelReceiptPage />) },
  { path: '/week', element: commercial(customer(<WeekPage />)) },
  { path: '/subscription', element: commercial(customer(<SubscriptionPage />)) },
  { path: '/work', element: commercial(customer(<AreasPage />)) },
  { path: '/work/:organisationId', element: commercial(customer(<OrganisationPage />)) },
  { path: '/staff', element: commercial(customer(<StaffPage />)) },
  { path: '/staff/permissions', element: commercial(customer(<StaffPermissionsPage />)) },
  { path: '/partner/apply', element: commercial(customer(<ApplyPage />)) },
  { path: '/work/:organisationId/approval', element: commercial(customer(<ApprovalPage />)) },
  { path: '/work/:organisationId/kitchens', element: commercial(customer(<KitchensPage />)) },
  { path: '/work/:organisationId/kitchens/:kitchenId', element: commercial(customer(<KitchenSetupPage />)) },
  { path: '/work/:organisationId/times', element: commercial(customer(<TimesPage />)) },
  { path: '/work/:organisationId/team', element: commercial(customer(<TeamPage />)) },
  { path: '/work/:organisationId/pay', element: commercial(customer(<PayPage />)) },
  { path: '/staff/partners', element: commercial(customer(<PartnerChecksPage />)) },
  { path: '/staff/areas', element: commercial(customer(<OfferAreasPage />)) },
  { path: '/staff/content', element: commercial(customer(<ContentPage />)) },
  { path: '/staff/content/:kind/:id', element: commercial(customer(<ReviewPage />)) },
  { path: '/staff/meals', element: commercial(customer(<OfferMealsPage />)) },
  { path: '/staff/rates', element: commercial(customer(<RatesPage />)) },
  { path: '/staff/settings', element: commercial(customer(<SettingsPage />)) },
  { path: '/staff/figures', element: commercial(customer(<FiguresPage />)) },
  { path: '/staff/cases', element: commercial(customer(<CasesPage />)) },
  { path: '/staff/cases/:caseId', element: commercial(customer(<CasePage />)) },
  { path: '/staff/support', element: commercial(customer(<SupportPage />)) },
  { path: '/staff/refunds', element: commercial(customer(<RefundsPage />)) },
  { path: '/staff/pay', element: commercial(customer(<PartnerPayPage />)) },
  { path: '/staff/recall', element: commercial(customer(<RecallPage />)) },
  { path: '/staff/audit', element: commercial(customer(<AuditPage />)) },
  { path: '/work/:organisationId/proposals', element: commercial(customer(<ProposalsPage />)) },
  { path: '/work/:organisationId/cooking', element: commercial(customer(<CookingPage />)) },
  { path: '/work/:organisationId/cooking/:day/:batchId', element: commercial(customer(<BatchPage />)) },
  { path: '/work/:organisationId/shopping', element: commercial(customer(<ShoppingPage />)) },
  { path: '/staff/cooking', element: commercial(customer(<AllocationPage />)) },
  { path: '/work/:organisationId/packing', element: commercial(customer(<PackingPage />)) },
  { path: '/work/:organisationId/packing/:day/:code', element: commercial(customer(<BoxPage />)) },
  { path: '/work/:organisationId/labels/:day', element: commercial(customer(<LabelsPage />)) },
  { path: '/work/:organisationId/handover', element: commercial(customer(<HandoverPage />)) },
  { path: '/staff/runs', element: commercial(customer(<PlannedRunsPage />)) },
  { path: '/work/:organisationId/offers', element: commercial(customer(<OffersPage />)) },
  { path: '/work/:organisationId/runs', element: commercial(customer(<RunsPage />)) },
  { path: '/work/:organisationId/runs/:runId', element: commercial(customer(<RunPage />)) },
  { path: '/work/:organisationId/runs/:runId/stops/:stopId', element: commercial(customer(<StopPage />)) },
  { path: '/organisation-invitation', element: commercial(<InvitationPage />) },
  // Public: a person with a join link has no account yet.
  { path: '/join/:token', element: <JoinPage /> },
  { path: '*', element: <NotFoundPage /> },
]

export function createAppRouter() {
  return createBrowserRouter(routes)
}
