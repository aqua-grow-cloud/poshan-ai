import type { components } from './schema'

/**
 * The shapes the API publishes. They come from {@code openapi.json} (see {@code npm run api:types}), so a
 * change to an endpoint that is not mirrored here fails the type check instead of failing for a user.
 */
export type Schemas = components['schemas']
