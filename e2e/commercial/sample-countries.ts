// DEVELOPMENT ONLY. What the sample data of each country consists of. All names, numbers and values are invented.
// Names begin differently in each country, so that a test never finds two of a kind.

type Category = 'BREAKFAST' | 'LUNCH' | 'DINNER'

export type Country = {
  market: string
  area: string
  postcodes: [string, ...string[]]
  practice: string
  kitchenCompany: string
  kitchens: string[]
  kitchenAddress: { street: string; houseNumber: string; city: string; region?: string; phone: string }
  allergens: string[]
  couriers: [string, string]
  /** What partners state about themselves in this country. */
  details: Record<string, string>
  /** What a kitchen gets for a portion, in hundredths. */
  cookedCents: number
  taxPercent: number
  cuisine: string
  /** Per 100 g: protein, carbohydrate, fat, fibre. */
  ingredients: { name: string; dietClass: 'VEGAN' | 'VEGETARIAN' | 'ANIMAL'; values: [number, number, number, number]; allergens: string[] }[]
  /** Each makes 300 g. */
  meals: { name: string; category: Category; priceCents: number; parts: Record<string, number> }[]
  /**
   * Meals of one category take turns, and the others are offered as a swap. The last plan is
   * published last, so it says whether everything is there.
   */
  plans: { name: string; goal: string; meals: string[] }[]
}

export const GERMANY: Country = {
  market: 'DE',
  area: 'Stuttgart centre (sample)',
  postcodes: ['70173', '70174', '70176'],
  practice: 'Sample Nutrition',
  kitchenCompany: 'Sample Kitchens',
  kitchens: ['Sample Kitchen North', 'Sample Kitchen South'],
  kitchenAddress: { street: 'Herdweg', houseNumber: '1', city: 'Stuttgart', phone: '+49 711 1234567' },
  allergens: ['MILK', 'CEREALS_CONTAINING_GLUTEN'],
  couriers: ['Sample Couriers East', 'Sample Couriers West'],
  details: {
    legalName: 'Sample GmbH',
    taxNumber: '99/123/45678',
    iban: 'DE89370400440532013000', // the well-known example number
  },
  cookedCents: 400,
  taxPercent: 7,
  cuisine: 'Sample',
  ingredients: [
    { name: 'Sample oats', dietClass: 'VEGAN', values: [13, 59, 7, 10], allergens: ['CEREALS_CONTAINING_GLUTEN'] },
    { name: 'Sample lentils', dietClass: 'VEGAN', values: [24, 50, 2, 17], allergens: [] },
    { name: 'Sample rice', dietClass: 'VEGAN', values: [7, 78, 1, 1], allergens: [] },
    { name: 'Sample yoghurt', dietClass: 'VEGETARIAN', values: [4, 5, 4, 0], allergens: ['MILK'] },
    { name: 'Sample vegetables', dietClass: 'VEGAN', values: [2, 6, 0, 3], allergens: [] },
  ],
  meals: [
    { name: 'Oats with yoghurt', category: 'BREAKFAST', priceCents: 550, parts: { 'Sample oats': 60, 'Sample yoghurt': 240 } },
    { name: 'Oats with vegetables', category: 'BREAKFAST', priceCents: 520, parts: { 'Sample oats': 80, 'Sample vegetables': 220 } },
    { name: 'Lentils with rice', category: 'LUNCH', priceCents: 890, parts: { 'Sample lentils': 90, 'Sample rice': 80, 'Sample vegetables': 130 } },
    { name: 'Rice with vegetables', category: 'LUNCH', priceCents: 850, parts: { 'Sample rice': 100, 'Sample vegetables': 200 } },
    { name: 'Lentil stew', category: 'DINNER', priceCents: 950, parts: { 'Sample lentils': 100, 'Sample vegetables': 200 } },
    { name: 'Rice with yoghurt', category: 'DINNER', priceCents: 920, parts: { 'Sample rice': 90, 'Sample yoghurt': 210 } },
  ],
  plans: [
    {
      name: 'Sample week: vegetarian',
      goal: 'Varied vegetarian food',
      meals: ['Oats with yoghurt', 'Oats with vegetables', 'Lentils with rice', 'Rice with vegetables', 'Lentil stew', 'Rice with yoghurt'],
    },
  ],
}

const VEGETARIAN_BREAKFASTS = ['Idli with sambar', 'Vegetable upma']

/** Chebrole and the villages around it, in the post district of Eluru. India is open in development only. */
export const INDIA: Country = {
  market: 'IN',
  area: 'West Godavari (sample)',
  postcodes: ['534406'],
  practice: 'West Godavari Nutrition (sample)',
  kitchenCompany: 'West Godavari Kitchens (sample)',
  kitchens: ['West Godavari Kitchen 1 (sample)', 'West Godavari Kitchen 2 (sample)'],
  kitchenAddress: {
    street: 'Main Road',
    houseNumber: 'Door 1-1',
    city: 'Chebrole',
    region: 'Andhra Pradesh',
    phone: '+91 90000 00001',
  },
  allergens: ['MILK', 'CEREALS_CONTAINING_GLUTEN', 'EGGS'],
  couriers: ['West Godavari Riders East (sample)', 'West Godavari Riders West (sample)'],
  details: {
    legalName: 'West Godavari Foods (sample)',
    taxNumber: 'AAPFU0939F', // the well-known example PAN
    salesTaxNumber: '37AAPFU0939F1ZV',
    accountNumber: '001234567890',
    bankCode: 'SBIN0001234',
    foodLicence: '10012345000123',
  },
  cookedCents: 6_000,
  taxPercent: 5,
  cuisine: 'Andhra',
  ingredients: [
    { name: 'India sample rice', dietClass: 'VEGAN', values: [7, 78, 1, 1], allergens: [] },
    { name: 'India sample urad dal', dietClass: 'VEGAN', values: [23, 51, 2, 12], allergens: [] },
    { name: 'India sample toor dal', dietClass: 'VEGAN', values: [22, 55, 2, 9], allergens: [] },
    { name: 'India sample semolina', dietClass: 'VEGAN', values: [11, 68, 1, 4], allergens: ['CEREALS_CONTAINING_GLUTEN'] },
    { name: 'India sample wheat flour', dietClass: 'VEGAN', values: [11, 64, 2, 11], allergens: ['CEREALS_CONTAINING_GLUTEN'] },
    { name: 'India sample vegetables', dietClass: 'VEGAN', values: [2, 6, 0, 3], allergens: [] },
    { name: 'India sample oil', dietClass: 'VEGAN', values: [0, 0, 100, 0], allergens: [] },
    { name: 'India sample curd', dietClass: 'VEGETARIAN', values: [3, 4, 4, 0], allergens: ['MILK'] },
    { name: 'India sample paneer', dietClass: 'VEGETARIAN', values: [19, 5, 22, 0], allergens: ['MILK'] },
    { name: 'India sample egg', dietClass: 'VEGETARIAN', values: [13, 1, 10, 0], allergens: ['EGGS'] },
    { name: 'India sample chicken', dietClass: 'ANIMAL', values: [21, 0, 5, 0], allergens: [] },
  ],
  meals: [
    {
      name: 'Idli with sambar',
      category: 'BREAKFAST',
      priceCents: 9_000,
      parts: { 'India sample rice': 60, 'India sample urad dal': 20, 'India sample toor dal': 30, 'India sample vegetables': 190 },
    },
    {
      name: 'Vegetable upma',
      category: 'BREAKFAST',
      priceCents: 8_000,
      parts: { 'India sample semolina': 80, 'India sample vegetables': 210, 'India sample oil': 10 },
    },
    {
      name: 'Rice with tomato dal',
      category: 'LUNCH',
      priceCents: 14_000,
      parts: { 'India sample rice': 90, 'India sample toor dal': 50, 'India sample vegetables': 150, 'India sample oil': 10 },
    },
    {
      name: 'Curd rice with vegetables',
      category: 'LUNCH',
      priceCents: 12_000,
      parts: { 'India sample rice': 90, 'India sample curd': 160, 'India sample vegetables': 50 },
    },
    {
      name: 'Chicken curry with rice',
      category: 'LUNCH',
      priceCents: 22_000,
      parts: { 'India sample chicken': 120, 'India sample rice': 80, 'India sample vegetables': 90, 'India sample oil': 10 },
    },
    {
      name: 'Chapati with vegetable curry',
      category: 'DINNER',
      priceCents: 13_000,
      parts: { 'India sample wheat flour': 90, 'India sample vegetables': 195, 'India sample oil': 15 },
    },
    {
      name: 'Paneer curry with rice',
      category: 'DINNER',
      priceCents: 18_000,
      parts: { 'India sample paneer': 80, 'India sample rice': 80, 'India sample vegetables': 130, 'India sample oil': 10 },
    },
    {
      name: 'Egg curry with rice',
      category: 'DINNER',
      priceCents: 16_000,
      parts: { 'India sample egg': 100, 'India sample rice': 80, 'India sample vegetables': 110, 'India sample oil': 10 },
    },
  ],
  plans: [
    {
      name: 'Andhra week: vegetarian',
      goal: 'Varied vegetarian food',
      meals: [
        ...VEGETARIAN_BREAKFASTS,
        'Rice with tomato dal',
        'Curd rice with vegetables',
        'Chapati with vegetable curry',
        'Paneer curry with rice',
      ],
    },
    {
      name: 'Andhra week: with egg and chicken',
      goal: 'Varied food with egg and chicken',
      meals: [...VEGETARIAN_BREAKFASTS, 'Chicken curry with rice', 'Rice with tomato dal', 'Egg curry with rice', 'Paneer curry with rice'],
    },
  ],
}
