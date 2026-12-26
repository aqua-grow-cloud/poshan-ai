/** Grams below a kilo, kilos from there on. */
export const weight = (grams: number) =>
  grams < 1000 ? `${grams} g` : `${(grams / 1000).toLocaleString('en-GB', { maximumFractionDigits: 2 })} kg`
