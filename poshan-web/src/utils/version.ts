/** The release this bundle was built from; "dev" outside the release pipeline. */
export const APP_VERSION: string = import.meta.env.VITE_APP_VERSION || 'dev'
