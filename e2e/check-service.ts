import type { FullConfig } from '@playwright/test'

/** Already running apps are reused, so make sure they are the service this run is about. */
export default async function checkService(config: FullConfig) {
  const wanted = process.env.E2E_SERVICE === 'commercial'
  const response = await fetch(`${config.projects[0]?.use.baseURL}/api/v1/version`)
  const { commercial } = (await response.json()) as { commercial: boolean }
  if (commercial !== wanted) {
    throw new Error(
      `The running API has the commercial service switched ${commercial ? 'on' : 'off'}, but this run needs it ` +
        `${wanted ? 'on' : 'off'}. Stop that API, or start it with POSHAN_COMMERCIAL_ENABLED=${wanted}.`,
    )
  }
}
