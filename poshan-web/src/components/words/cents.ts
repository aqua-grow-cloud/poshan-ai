/** An amount as typed, in whole cents or paise. Rounded, because 8.95 * 100 is not exactly 895 for a computer. */
export const cents = (typed: string) => Math.round(Number(typed) * 100)
