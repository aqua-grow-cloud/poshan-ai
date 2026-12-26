/** Every word of the customer screens, in one place so that another language can be added (ADR 0014). */
export const text = {
  menu: { label: 'Main', week: 'My week', discover: 'Discover', subscription: 'Subscription', account: 'Account' },
  home: {
    title: 'A week of meals, cooked and delivered near you',
    intro: 'Nutritionists plan the week, kitchens in your area cook it, and local delivery partners bring it to you.',
    stepsTitle: 'How it works',
    steps: [
      { title: 'Choose a plan', body: 'Pick the meals and days that suit you.' },
      { title: 'Choose when we deliver', body: 'The evening before, in the morning or at midday.' },
      { title: 'Follow your week', body: 'See who cooks and who delivers each meal.' },
    ],
    whoTitle: 'Who can order',
    who: 'Poshan AI is for adults. For their safety, people with a food allergy cannot order.',
    discover: 'Discover plans',
  },
  signIn: { title: 'Please sign in', body: 'You need to be signed in to see this page.' },
  discover: { title: 'Discover', empty: 'Plans and meals will appear here soon.' },
  week: { title: 'My week', empty: 'Your meals will appear here, day by day.' },
  subscription: { title: 'Subscription', empty: 'Your plan, payments and invoices will appear here.' },
  account: {
    title: 'Account',
    name: 'Name',
    email: 'Email',
    emailStatus: 'Email confirmation',
    confirmed: 'Confirmed',
    notConfirmed: 'Not confirmed yet',
    unknown: 'Not available',
  },
} as const
