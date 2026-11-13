/**
 * The wording a new member agrees to, by the version the API expects. A version this build does not know
 * cannot be shown, so the form refuses to continue rather than record consent to words nobody saw.
 */
const DECLARATIONS: Record<string, string> = {
  '2026-11-v1':
    'I am an adult and I have no food allergies. I understand that Poshan AI makes no promise about allergy safety.',
}

export function declarationText(version: string): string | undefined {
  return DECLARATIONS[version]
}
