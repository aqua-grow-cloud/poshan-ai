import { setupServer } from 'msw/node'

/** Network-level mock of poshan-api. Each test registers the responses it needs. */
export const server = setupServer()
