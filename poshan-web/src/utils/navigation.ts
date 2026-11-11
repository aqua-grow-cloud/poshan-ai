/**
 * Full-page navigation, used for login and logout because both leave the single-page app.
 * Kept behind a function so tests can observe it.
 */
export function redirectTo(url: string): void {
  window.location.assign(url)
}
