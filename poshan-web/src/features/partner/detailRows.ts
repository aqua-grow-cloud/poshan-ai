import { VEHICLE } from '@/components/work/words'
import type { Verification } from './api'
import { text } from './text'

const words = text.approval

/** The filled-in details as rows; what was not asked for is left out. */
export const detailRows = (verification: Verification) =>
  [
    [words.legalName, verification.legalName],
    [words.taxNumber, verification.taxNumber],
    [words.iban, verification.ibanEnding ? `•••• ${verification.ibanEnding}` : null],
    [words.publicTitle, verification.publicTitle],
    [words.qualification, verification.qualification],
    [words.issuer, verification.issuer],
    [words.vehicle, verification.vehicle ? VEHICLE[verification.vehicle] : null],
  ].flatMap(([label, value]) => (label && value ? [[label, value] as const] : []))
