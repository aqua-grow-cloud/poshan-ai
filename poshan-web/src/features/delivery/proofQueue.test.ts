import 'fake-indexeddb/auto'
import { beforeEach, expect, it } from 'vitest'
import { ApiError } from '@/services/api/client'
import { type AtTheDoor, forget, sendAll, store, waiting } from './proofQueue'

const proof = (stopId: string, owner = 'alice'): AtTheDoor => ({
  owner,
  organisationId: 'o2',
  runId: 'r1',
  stopId,
  kind: 'delivery',
  fields: { boxCode: 'BOXAAA22', handoverCode: '1234' },
  photo: null,
  at: '2027-01-05T10:10:00.000Z',
})

beforeEach(async () => {
  for (const owner of ['alice', 'bob']) {
    for (const { stopId } of await waiting(owner)) {
      await forget(owner, stopId)
    }
  }
})

it('keeps proofs of one person apart from those of another', async () => {
  await store(proof('s1'))
  await store(proof('s2', 'bob'))
  expect((await waiting('alice')).map((item) => item.stopId)).toEqual(['s1'])
})

it('sends in the order in which things happened, and forgets what arrived', async () => {
  await store({ ...proof('s2'), at: '2027-01-05T10:20:00.000Z' })
  await store(proof('s1'))
  const sent: string[] = []
  await sendAll('alice', (item) => {
    sent.push(item.stopId)
    return Promise.resolve()
  })
  expect(sent).toEqual(['s1', 's2'])
  expect(await waiting('alice')).toEqual([])
})

it('stops at the first lost connection and keeps everything that is left', async () => {
  await store(proof('s1'))
  await store({ ...proof('s2'), at: '2027-01-05T10:20:00.000Z' })
  let calls = 0
  await sendAll('alice', () => {
    calls += 1
    return Promise.reject(new TypeError('Failed to fetch'))
  })
  expect(calls).toBe(1)
  expect(await waiting('alice')).toHaveLength(2)
})

it('remembers why the server refused a proof and does not send it again by itself', async () => {
  await store(proof('s1'))
  await store({ ...proof('s2'), at: '2027-01-05T10:20:00.000Z' })
  const answer = (item: AtTheDoor) =>
    item.stopId === 's1' ? Promise.reject(new ApiError(409, "This is not the customer's code.")) : Promise.resolve()
  await sendAll('alice', answer)
  const left = await waiting('alice')
  expect(left).toHaveLength(1)
  expect(left[0]?.refused).toBe("This is not the customer's code.")

  let calls = 0
  await sendAll('alice', () => {
    calls += 1
    return Promise.resolve()
  })
  expect(calls).toBe(0)
})

it('tries again after a failure of the server itself or an ended session', async () => {
  await store(proof('s1'))
  for (const status of [401, 503]) {
    await sendAll('alice', () => Promise.reject(new ApiError(status, 'no')))
  }
  expect((await waiting('alice'))[0]?.refused).toBeUndefined()
})
