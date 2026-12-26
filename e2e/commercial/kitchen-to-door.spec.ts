import { type Browser, expect, type Page, test } from '@playwright/test'
import { alice, bob, operator } from '../tests/users'
import { handleWhatCameAfter } from './after-delivery'
import { Caller, getStarted, type Id, moveClock, newCustomer, openOrder, overflow, signedIn, signUp } from './helpers'

// Two customers pay for a Wednesday; no other test orders for that day. The test then moves the clock of the server
// from step to step: kitchens are asked, cook on Tuesday, pack, and hand over to a driver who delivers on Wednesday.

const TABLET = { width: 820, height: 1180 }
const PHONE = { width: 360, height: 740 }
/** A picture of one pixel. */
const PIXEL = Buffer.from(
  'iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNk+M9QDwADhgGAWjR9awAAAABJRU5ErkJggg==',
  'base64',
)

type Organisation = Id & { type: string; name: string; hygieneConfirmed: boolean }
type Kitchen = Id & { name: string }
type Box = { code: string; meals: { code: string }[] }
type Courier = { organisation: Organisation; person: Caller; page: Page }
type Run = Id & { code: string; kitchen: string; serviceDate: string; status: string; stops: { boxCode: string }[] }

const addDays = (day: string, days: number) =>
  new Date(Date.parse(`${day}T00:00:00Z`) + days * 86_400_000).toISOString().slice(0, 10)

/** A time of day in Germany, in summer and in winter. */
function inGermany(day: string, time: string): Date {
  const asUtc = new Date(`${day}T${time}:00Z`)
  const hour = Number(
    new Intl.DateTimeFormat('en-GB', { timeZone: 'Europe/Berlin', hour: '2-digit', hourCycle: 'h23' }).format(asUtc),
  )
  return new Date(asUtc.getTime() - (hour - asUtc.getUTCHours()) * 3_600_000)
}

async function orderWednesday(browser: Browser, mayLeave: boolean) {
  const who = newCustomer()
  const page = await (await browser.newContext()).newPage()
  const customer = new Caller(page, who.email)
  await signUp(page, who)
  await getStarted(page)
  if (mayLeave) {
    const [address] = await customer.get<object[]>('/me/addresses')
    await customer.send('PUT', '/me/addresses', { ...address, unattendedAllowed: true })
  }
  await openOrder(page, ['Wednesday'])
  await page.getByRole('checkbox', { name: 'At midday' }).check()
  await page.getByRole('checkbox', { name: 'The evening before' }).uncheck()
  await page.getByRole('button', { name: 'Leave out all of them' }).click()
  await page.getByRole('button', { name: /Order and pay/ }).click()
  await expect(page.getByText('Your subscription is active')).toBeVisible()
  return customer
}

/** The timed jobs need a moment after the clock was moved. */
const soon = (check: () => Promise<void>) => expect(check).toPass({ timeout: 60_000, intervals: [1_000] })

async function scan(page: Page, label: string, code: string) {
  await page.getByLabel(label).fill(code)
  await page.getByLabel(label).press('Enter')
}

/** Someone who drives for one of the sample companies, with the phone in the hand. */
async function driverOf(person: Caller, name: string, staff: Caller): Promise<Courier> {
  const organisation = (await person.get<Organisation[]>('/organisations')).find((item) => item.name === name)
  if (!organisation) {
    throw new Error('The sample data is missing.')
  }
  if (!organisation.hygieneConfirmed) {
    await person.send('POST', `/organisations/${organisation.id}/hygiene-confirmation`)
  }
  await staff.send('POST', `/operator/organisations/${organisation.id}/rates`, {
    kind: 'BOX_DELIVERED',
    amountCents: 350,
    validFrom: new Date().toISOString().slice(0, 10),
  })
  // A context of its own: this phone loses its connection.
  const context = await person.page.context().browser()?.newContext({
    storageState: await person.page.context().storageState(),
    viewport: PHONE,
  })
  if (!context) {
    throw new Error('There is no browser.')
  }
  return { organisation, person, page: await context.newPage() }
}

/** When this test broke off earlier, its driver is still busy at the time of the new run. */
async function getFree({ organisation, person }: Courier, day: string) {
  const path = `/organisations/${organisation.id}`
  for (const run of await person.get<Run[]>(`${path}/runs`)) {
    const isTaken = run.status === 'COLLECTED' || run.status === 'EN_ROUTE'
    if (run.serviceDate === day && (isTaken || run.status === 'ACCEPTED')) {
      const action = isTaken ? 'breakdown' : 'withdrawal'
      await person.send('POST', `${path}/runs/${run.id}/${action}`, { reason: 'The test broke off' })
    }
  }
  for (const offer of await person.get<Id[]>(`${path}/delivery-offers`)) {
    await person.send('POST', `${path}/delivery-offers/${offer.id}/rejection`, {})
  }
}

// Also after a timeout, when the test itself can do nothing any more.
test.afterEach(async ({ browser }) => {
  await moveClock(await signedIn(browser, operator), null)
})

test('a paid meal goes from the kitchen to the door', async ({ browser }) => {
  test.setTimeout(420_000)
  const staff = await signedIn(browser, operator)
  const partner = await signedIn(browser, bob)
  const mine = await partner.get<Organisation[]>('/organisations')
  const company = mine.find((item) => item.name === 'Sample Kitchens')
  if (!company) {
    throw new Error('The sample data is missing.')
  }
  if (!company.hygieneConfirmed) {
    await partner.send('POST', `/organisations/${company.id}/hygiene-confirmation`)
  }
  // Two runs at the same time need two drivers.
  const couriers = [
    await driverOf(partner, 'Sample Couriers West', staff),
    await driverOf(await signedIn(browser, alice), 'Sample Couriers East', staff),
  ]
  const kitchens = await partner.get<Kitchen[]>(`/organisations/${company.id}/kitchens`)
  const [area] = (await staff.get<(Id & { postcodes: string[] })[]>('/organisations/areas')).filter((item) =>
    item.postcodes.includes('70173'),
  )

  const customers = [await orderWednesday(browser, false), await orderWednesday(browser, true)]
  const [first] = customers
  const [subscription] = (await first?.get<{ startWeek: string }[]>('/me/subscriptions')) ?? []
  const week = subscription?.startWeek ?? ''
  const cookingDay = addDays(week, 1)
  const deliveryDay = addDays(week, 2)
  const work = `/work/${company.id}`

  const allRuns = () => staff.get<Run[]>(`/operator/areas/${area?.id}/runs/${week}`)

  // Thursday evening: everything is paid and every meal has a kitchen. Staff ask the kitchens.
  await moveClock(staff, inGermany(addDays(week, -4), '18:01'))
  const planning = staff.page
  const ofWeek = `?area=${area?.id}&week=${week}`
  const wednesday = planning.locator('section').filter({ has: planning.getByRole('heading', { name: /^Wednesday/ }) })
  await soon(async () => {
    await planning.goto(`/staff/cooking${ofWeek}`)
    await expect(wednesday.getByText('Planned').first()).toBeVisible({ timeout: 3_000 })
  })
  await planning.getByRole('button', { name: /^Ask the kitchens/ }).click()
  await expect(planning.getByRole('button', { name: /^Ask the kitchens/ })).toHaveCount(0)
  await expect(wednesday.getByText('Asked').first()).toBeVisible()

  // The kitchens accept.
  const kitchen = partner.page
  await kitchen.setViewportSize(TABLET)
  for (const { id, name } of kitchens) {
    const proposals = await partner.get<unknown[]>(`/kitchens/${id}/proposals`)
    await kitchen.goto(`${work}/proposals`)
    await kitchen.getByLabel('Kitchen', { exact: true }).selectOption(name)
    const accept = kitchen.getByRole('button', { name: /^Accept \d+ portions?/ })
    for (let left = proposals.length; left > 0; left -= 1) {
      await expect(accept).toHaveCount(left)
      await accept.first().click()
    }
    await expect(kitchen.getByText('Nobody asks your kitchen for anything right now.')).toBeVisible()
  }

  const known = new Set((await allRuns()).flatMap((run) => run.stops.map((stop) => stop.boxCode)))

  // Saturday noon: boxes are grouped into runs. Staff look for a driver, who accepts.
  await moveClock(staff, inGermany(addDays(week, -2), '12:01'))
  const runsOfDay = async () => (await allRuns()).filter((run) => run.serviceDate === deliveryDay)
  let runs: Run[] = []
  await soon(async () => {
    runs = (await runsOfDay()).filter((run) => run.stops.some((stop) => !known.has(stop.boxCode)))
    expect(runs.flatMap((run) => run.stops)).toHaveLength(customers.length)
  })
  await planning.goto(`/staff/runs${ofWeek}`)
  const driverOfRun = new Map<string, Courier>()
  for (const [index, run] of runs.entries()) {
    const courier = couriers[index]
    if (!courier) {
      throw new Error('There are more runs than drivers.')
    }
    await getFree(courier, deliveryDay)
    driverOfRun.set(run.id, courier)
    const { organisation, page: driving } = courier
    const card = planning.getByRole('group', { name: `Run ${run.code}` })
    await card.getByRole('button', { name: 'Look for a driver' }).click()
    await card.getByRole('button', { name: 'Choose a company' }).click()
    await card.getByRole('checkbox', { name: new RegExp(organisation.name) }).check()
    await card.getByRole('button', { name: 'Ask these companies' }).click()
    await expect(card.getByText(`${organisation.name}: asked`)).toBeVisible()

    await driving.goto(`/work/${organisation.id}/offers`)
    expect(await overflow(driving)).toBeLessThanOrEqual(0)
    await driving.getByRole('button', { name: 'Accept' }).click()
    await expect(driving.getByRole('heading', { level: 1, name: 'Runs' })).toBeVisible()
    await expect(driving.getByRole('link', { name: `Run ${run.code}` })).toBeVisible()
  }

  // Tuesday: cook with lots and temperatures, then pack.
  await moveClock(staff, inGermany(cookingDay, '08:00'))
  const packed = new Set<string>()
  for (const { id, name } of kitchens) {
    const day = `from=${cookingDay}&to=${cookingDay}`
    const batches = (await partner.get<(Id & { status: string; needs: { name: string }[] })[]>(`/kitchens/${id}/schedule?${day}`))
      .filter((batch) => batch.status === 'ACCEPTED')
    if (batches.length === 0) {
      continue
    }
    await kitchen.goto(`${work}/cooking`)
    await kitchen.getByLabel('Kitchen', { exact: true }).selectOption(name)
    for (const batch of batches) {
      await kitchen.goto(`${work}/cooking/${cookingDay}/${batch.id}`)
      await kitchen.getByRole('button', { name: 'Start cooking' }).click()
      for (const [index, need] of batch.needs.entries()) {
        await kitchen.getByLabel('Ingredient', { exact: true }).selectOption({ label: need.name })
        await kitchen.getByLabel('Supplier').fill('Farm shop')
        await kitchen.getByLabel('Lot number').fill(`L-${index + 1}`)
        await kitchen.getByRole('button', { name: 'Record lot' }).click()
        await expect(kitchen.getByText(`${index + 1} of ${batch.needs.length} ingredients have a lot`)).toBeVisible()
      }
      await kitchen.getByLabel('Hottest point in °C').fill('80')
      await kitchen.getByLabel('After cooling in °C').fill('4')
      await kitchen.getByRole('button', { name: 'Record temperatures' }).click()
      await expect(kitchen.getByText('Last measured: 80 °C, after cooling 4 °C.')).toBeVisible()
    }

    const open = (await partner.get<(Box & { status: string })[]>(`/kitchens/${id}/boxes?productionDate=${cookingDay}`))
      .filter((box) => box.status === 'OPEN')
    for (const box of open) {
      packed.add(box.code)
      await kitchen.goto(`${work}/packing?day=${cookingDay}`)
      expect(await overflow(kitchen)).toBeLessThanOrEqual(0)
      await scan(kitchen, 'Scan or type a box', box.code)
      for (const meal of box.meals) {
        await scan(kitchen, 'Scan or type a portion', meal.code)
        await expect(kitchen.getByText(`${meal.code} is in the box.`)).toBeVisible()
      }
      await kitchen.getByLabel('Temperature in the box in °C').fill('4')
      await kitchen.getByLabel('The label is on the box.').check()
      await kitchen.getByLabel('The box is sealed.').check()
      await kitchen.getByRole('button', { name: 'Close the box' }).click()
      await expect(kitchen.getByText('Packed', { exact: true })).toBeVisible()

      await kitchen.getByRole('link', { name: 'Print the label' }).click()
      const label = kitchen.getByRole('article', { name: `Label of box ${box.code}` })
      await expect(label.getByRole('img', { name: `Code ${box.code}` })).toBeVisible()
      await expect(label.getByText('Use by')).toHaveCount(box.meals.length)
    }
  }
  // More than these when the test broke off earlier.
  expect([...packed]).toEqual(expect.arrayContaining(runs.flatMap((run) => run.stops.map((stop) => stop.boxCode))))

  // Wednesday: the kitchen and the driver scan the same boxes, each on their own screen.
  await moveClock(staff, inGermany(deliveryDay, '10:00'))
  for (const run of runs) {
    const { organisation, page: driving } = driverOfRun.get(run.id) as Courier
    await driving.goto(`/work/${organisation.id}/runs/${run.id}`)
    await expect(driving.getByRole('img', { name: `Code ${run.code}` })).toBeVisible()
    await kitchen.goto(`${work}/handover`)
    await kitchen.getByLabel('Kitchen', { exact: true }).selectOption(run.kitchen)
    await scan(kitchen, "Scan or type the driver's code", run.code)
    for (const [index, { boxCode }] of run.stops.entries()) {
      await scan(kitchen, 'Scan or type a box', boxCode)
      await expect(kitchen.getByText(`${index + 1} of ${run.stops.length} boxes given out`)).toBeVisible()
      await scan(driving, 'Scan or type a box', boxCode)
      await expect(driving.getByText(`You have ${index + 1} of ${run.stops.length} boxes`)).toBeVisible()
    }
    await kitchen.getByLabel('How many boxes did you count?').fill(String(run.stops.length))
    await kitchen.getByLabel('Temperature of the boxes in °C').fill('4')
    await kitchen.getByRole('button', { name: 'Confirm the handover' }).click()
    await expect(kitchen.getByText('You have confirmed. Now the driver confirms on their phone.')).toBeVisible()
    await driving.getByLabel('How many boxes did you count?').fill(String(run.stops.length))
    await driving.getByLabel('All boxes are closed, dry and cold.').check()
    await driving.getByRole('button', { name: 'I have the boxes' }).click()
    await driving.getByRole('button', { name: 'Start driving' }).click()
    await expect(driving.getByRole('button', { name: 'I cannot go on' })).toBeVisible()
    expect(await overflow(driving)).toBeLessThanOrEqual(0)
    await expect(kitchen.getByText(/boxes were handed over at 4 °C/)).toBeVisible({ timeout: 10_000 })
  }

  // At the doors: one customer tells the code while the phone has no connection, the other allows a photo.
  await moveClock(staff, inGermany(deliveryDay, '11:05'))
  for (const run of runs) {
    const { page: driving } = driverOfRun.get(run.id) as Courier
    // The phone tells the server when something happened without a connection.
    await driving.clock.setSystemTime(inGermany(deliveryDay, '11:05'))
    for (const { boxCode } of run.stops) {
      const stop = driving.getByRole('listitem').filter({ hasText: boxCode })
      await stop.getByRole('link').click()
      await scan(driving, 'Scan or type the box', boxCode)
      const photo = driving.getByLabel('Photo of the box at the door')
      await expect(driving.getByText('This is the right box.')).toBeVisible()
      if (await photo.isVisible()) {
        await photo.setInputFiles({ name: 'door.png', mimeType: 'image/png', buffer: PIXEL })
        await driving.getByRole('button', { name: 'Delivered' }).click()
      } else {
        await first?.page.goto('/week')
        const code = first?.page.getByText('Tell the driver this code:').first().locator('strong')
        await driving.getByLabel("The customer's code").fill((await code?.innerText()) ?? '')
        await driving.context().setOffline(true)
        await driving.getByRole('button', { name: 'Delivered' }).click()
        await expect(driving.getByText(/1 stop is saved on this phone/)).toBeVisible()
        await expect(stop.getByText('Saved, not sent yet')).toBeVisible()
        await driving.context().setOffline(false)
      }
      await expect(driving.getByRole('heading', { level: 1, name: `Run ${run.code}` })).toBeVisible()
      await expect(stop.getByText('Delivered')).toBeVisible()
      await expect(driving.getByText(/saved on this phone/)).toHaveCount(0)
    }
  }

  await planning.goto(`/staff/runs${ofWeek}`)
  for (const run of runs) {
    await expect(planning.getByRole('group', { name: `Run ${run.code}` }).getByText('Finished')).toBeVisible()
  }
  for (const customer of customers) {
    const [paid] = await customer.get<{ meals: { date: string; status: string }[] }[]>(`/me/weeks/${week}`)
    const arrived = paid?.meals.filter((meal) => meal.date === deliveryDay && meal.status === 'DELIVERED')
    expect(arrived).toHaveLength(2)
  }

  // What staff do about it afterwards.
  for (const { boxCode } of runs.flatMap((run) => run.stops)) {
    const [meal] = await staff.get<{ email: string }[]>(`/operator/trace/boxes/${boxCode}`)
    if (first && area && meal?.email === first.email) {
      await handleWhatCameAfter({ staff: planning, customer: first, areaId: area.id, day: deliveryDay, boxCode })
      return
    }
  }
  throw new Error('The box of the first customer was not found.')
})
