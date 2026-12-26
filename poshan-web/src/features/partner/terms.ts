/**
 * The partner terms by the version the API expects. A version this build does not know cannot be shown, so nobody can
 * agree to it. DRAFT: a lawyer has to write the real text before the service opens.
 */
const TERMS: Record<string, readonly string[]> = {
  '2026-12-draft1': [
    'This is a draft for development. A lawyer has not checked it, and it is not a contract.',
    'You work only with valid papers. When one runs out, you upload the new one before that day.',
    'What you accept, you do. If something goes wrong, you report it at once in the app.',
    'You use the names and addresses of customers only to deliver their meals.',
    'We pay you the rates agreed with you for work that was done.',
  ],
}

export const partnerTerms = (version: string): readonly string[] | undefined => TERMS[version]
