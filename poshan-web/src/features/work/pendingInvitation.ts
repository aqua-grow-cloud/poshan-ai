const KEY = 'poshan.invitation'

/**
 * The secret of an invitation while its owner signs in, which leaves the app and comes back to the start page. It
 * stays in this browser tab only. Without storage the person opens the link in the email again.
 */
export const pendingInvitation = {
  get(): string {
    try {
      return sessionStorage.getItem(KEY) ?? ''
    } catch {
      return ''
    }
  },
  set(token: string) {
    try {
      sessionStorage.setItem(KEY, token)
    } catch {
      // Nothing to do: the link still works.
    }
  },
  clear() {
    try {
      sessionStorage.removeItem(KEY)
    } catch {
      // Nothing was stored.
    }
  },
}
