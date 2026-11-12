// Adds to the ImportMetaEnv that vite/client declares.
interface ImportMetaEnv {
  /** Set by the release pipeline when the image is built. */
  readonly VITE_APP_VERSION?: string
}
