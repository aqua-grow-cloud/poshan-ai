/**
 * The terms by the version the API expects. A version this build does not know cannot be shown, so nobody can agree to
 * it. DRAFT: a lawyer has to write the real text before the service opens.
 */
const TERMS: Record<string, readonly string[]> = {
  '2026-12-draft1': [
    'This is a draft for development. A lawyer has not checked it, and it is not a contract.',
    'You order meals for a week at a time. The subscription renews every week until you pause or cancel it.',
    'You can change, skip or cancel a week until it is fixed. The time is shown in your week.',
    'We charge each week when it is fixed. Meals you skipped before that are not charged.',
    'Our meals are not suitable for people with a food allergy or coeliac disease.',
  ],
}

export const customerTerms = (version: string): readonly string[] | undefined => TERMS[version]
