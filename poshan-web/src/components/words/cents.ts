/** Euros as typed, in whole cents. Rounded, because 8.95 * 100 is not exactly 895 for a computer. */
export const cents = (euros: string) => Math.round(Number(euros) * 100)
