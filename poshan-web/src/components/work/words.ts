import type { Schemas } from '@/services/api/contract'
import type { MyOrganisation, StaffPermission } from '@/services/api/work'

export const ORGANISATION_TYPE: Record<MyOrganisation['type'], string> = {
  NUTRITIONIST: 'Nutrition practice',
  KITCHEN: 'Kitchen',
  DELIVERY: 'Delivery company',
}

export const ROLE: Record<MyOrganisation['role'], string> = { OWNER: 'Owner', STAFF: 'Colleague' }

export const PERMISSION: Record<StaffPermission, { name: string; what: string }> = {
  OPERATIONS: { name: 'Operations', what: 'Check partners, assign meals, plan deliveries and handle urgent cases.' },
  CONTENT_REVIEW: { name: 'Content review', what: 'Check recipes and plans before they are published.' },
  FINANCE: { name: 'Finance', what: 'Decide refunds and pay partners.' },
  SUPPORT: { name: 'Support', what: 'Answer complaints and cancellations.' },
  CONFIGURATION: { name: 'Configuration', what: 'Open areas and change settings.' },
  RECALL: { name: 'Recall', what: 'Trace ingredients and stop unsafe meals.' },
  AUDIT: { name: 'Audit', what: 'Search the record of who did what.' },
}

type Verification = Schemas['VerificationView']
export const VERIFICATION_STATUS: Record<Verification['status'], string> = {
  DRAFT: 'Not sent yet',
  SUBMITTED: 'Being checked',
  MORE_NEEDED: 'We need more from you',
  APPROVED: 'Approved',
  REJECTED: 'Refused',
  SUSPENDED: 'Stopped for now',
}

export const DOCUMENT: Record<Schemas['DocumentView']['type'], string> = {
  QUALIFICATION: 'Proof of qualification',
  FOOD_BUSINESS_REGISTRATION: 'Food business registration',
  HYGIENE_PLAN: 'Hygiene plan (HACCP)',
  INSURANCE: 'Liability insurance',
  STAFF_INSTRUCTION: 'Hygiene instruction of the staff',
  IDENTITY: 'Proof of identity',
  DRIVING_LICENCE: 'Driving licence',
  COOLING_EQUIPMENT: 'Proof of cooling equipment',
  OTHER: 'Something else',
}

export const VEHICLE: Record<NonNullable<Verification['vehicle']>, string> = {
  BICYCLE: 'Bicycle',
  MOTORCYCLE: 'Motorcycle',
  CAR: 'Car',
  VAN: 'Van',
}

/** The menu around every work area. */
export const menuText = {
  label: 'Work',
  change: 'Change area',
  overview: 'Overview',
  permissions: 'Staff permissions',
  catalogue: 'Catalogue',
  cooking: 'Who cooks',
  runs: 'Runs',
  partners: 'Partners',
  meals: 'Meals',
  content: 'Content review',
  rates: 'Partner rates',
  areas: 'Areas',
  settings: 'Settings',
  approval: 'Approval',
  proposals: 'Proposals',
  cook: 'Cooking',
  shopping: 'Shopping list',
  packing: 'Packing',
  handover: 'Handover',
  offers: 'Offers',
  kitchens: 'Kitchens',
  times: 'Delivery times',
  team: 'Team',
  notMine: 'You do not work here',
  notMineHint: 'Ask an owner of the organisation to invite you.',
  ownerOnly: 'Only an owner can do this',
  ownerOnlyHint: 'Ask an owner of your organisation.',
  noPermission: 'You do not have the permission for this',
  noPermissionHint: 'Ask the platform operator for it.',
} as const

/** Work of a kitchen, as staff and the kitchen itself call it. */
export const BATCH_STATUS: Record<Schemas['KitchenBatchView']['status'], string> = {
  PLANNED: 'Planned',
  PROPOSED: 'Asked',
  ACCEPTED: 'Accepted',
  IN_PREPARATION: 'Being cooked',
  PREPARED: 'Cooked',
  PACKED: 'Packed',
  HANDED_OVER: 'Handed over',
  REJECTED: 'Refused',
  EXPIRED: 'Not answered',
  CANCELLED: 'Cancelled',
  FAILED: 'Failed',
}

/** One drive from a kitchen to the doors, as staff and drivers call it. */
export const RUN_STATUS: Record<Schemas['RunView']['status'], string> = {
  SUGGESTED: 'Suggested',
  SEARCHING: 'Looking for a driver',
  ACCEPTED: 'Accepted',
  COLLECTED: 'Collected',
  EN_ROUTE: 'On the way',
  FINISHED: 'Finished',
  CANCELLED: 'Cancelled',
}

export const STOP_STATUS: Record<Schemas['StopView']['status'], string> = {
  WAITING: 'In the kitchen',
  COLLECTED: 'Collected',
  EN_ROUTE: 'On the way',
  DELIVERED: 'Delivered',
  FAILED: 'Not delivered',
  CANCELLED: 'Cancelled',
}

/** Words that several work areas use. */
export const workText = {
  lastWeek: 'Week before',
  nextWeek: 'Next week',
  dayBefore: 'Day before',
  dayAfter: 'Next day',
  weekOf: (day: string) => `Week of ${day}`,
  kitchen: 'Kitchen',
  noKitchen: 'You are not assigned to a kitchen yet. Ask an owner.',
  hygiene: 'Please confirm your hygiene instruction first.',
  hygieneLink: 'Go to the confirmation',
  stopped: 'Stopped',
  code: (value: string) => `Code ${value}`,
  take: 'OK',
  openCamera: 'Use the camera',
  closeCamera: 'Close the camera',
  noCamera: 'The camera cannot be used. Type the code instead.',
  cameraPicture: 'Picture of the camera',
  print: 'Print',
} as const
