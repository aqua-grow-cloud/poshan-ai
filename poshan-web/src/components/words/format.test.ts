import { expect, it } from 'vitest'
import { portions } from './format'

it('counts one portion like people do', () => {
  expect([0, 1, 2].map(portions)).toEqual(['0 portions', '1 portion', '2 portions'])
})
