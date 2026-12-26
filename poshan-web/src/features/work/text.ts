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

/** Every word of the work areas, in one place so that another language can be added (ADR 0014). */
export const text = {
  menu: { label: 'Work', overview: 'Overview', permissions: 'Staff permissions', catalogue: 'Catalogue', change: 'Change area' },
  areas: {
    title: 'Where do you want to go?',
    list: 'Your areas',
    staff: 'Platform staff',
    staffHint: 'Run the service',
    customer: 'My meals',
    customerHint: 'Order and follow your own week',
  },
  organisation: {
    notMine: 'You do not work here',
    notMineHint: 'Ask an owner of the organisation to invite you.',
    about: 'About your work',
    type: 'Organisation',
    role: 'Your role',
    accept: 'May accept work',
    yes: 'Yes',
    no: 'No, an owner or a colleague does this',
    kitchens: 'Your kitchens',
    noKitchens: 'No kitchen yet.',
    team: 'Colleagues',
    hygiene: 'Before you handle food',
    hygieneHint: 'Until you confirm this, you cannot record any cooking or packing.',
    hygieneCheck: 'My hygiene instruction is valid.',
    confirm: 'Confirm',
  },
  staff: {
    title: 'Platform staff',
    none: 'You are not platform staff',
    noneHint: 'Ask the platform operator for a permission.',
    mine: 'Your permissions',
    empty: 'You have no permissions yet. As the operator you give them out, also to yourself. Every change is recorded.',
    catalogueHint: 'Import recipes and ingredients, then review and publish them.',
    permissionsHint: 'Decide who may do what.',
  },
  permissions: {
    title: 'Staff permissions',
    intro: 'Give people only what they need. Some decisions need a second person, so spread them.',
    give: 'Give a permission',
    email: 'Email',
    emailHint: 'The person needs an account with a confirmed email address.',
    permission: 'Permission',
    submit: 'Give permission',
    list: 'Who may do what',
    nobody: 'Nobody has a permission yet.',
    remove: 'Remove',
    removeLabel: (permission: string, name: string) => `Remove ${permission} from ${name}`,
  },
  invitation: {
    title: 'You are invited to join a team',
    signIn: 'Sign in with the email address the invitation was sent to.',
    create: 'Create an account',
    createHint: 'After creating an account and confirming your email, open the link in the invitation again.',
    signedInAs: (email: string) => `You are signed in as ${email}. The invitation works only for the address it was sent to.`,
    accept: 'Join the team',
    failed: 'You could not join the team',
    again: 'If you use another account, sign out, sign in with that one and open the link in the email again.',
    missing: 'This link is incomplete',
    missingHint: 'Please open the link in the email again.',
  },
} as const
