const DAY = 86_400_000
const asDay = (time: number) => new Date(time).toISOString().slice(0, 10)

export const addDays = (day: string, days: number) => asDay(Date.parse(`${day}T00:00:00Z`) + days * DAY)

export const mondayOf = (day: string) => addDays(day, -((new Date(`${day}T00:00:00Z`).getUTCDay() + 6) % 7))
