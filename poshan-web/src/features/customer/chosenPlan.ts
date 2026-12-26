const KEY = 'poshan.chosen-plan'

/**
 * The plan somebody picked before signing up. Signing in leaves the app and comes back to its start page, so the
 * choice waits in the browser. Without storage (private windows) it is forgotten, nothing else.
 */
export const chosenPlan = {
  get(): string | null {
    try {
      return localStorage.getItem(KEY)
    } catch {
      return null
    }
  },
  set(planId: string) {
    try {
      localStorage.setItem(KEY, planId)
    } catch {
      // Nothing to do: the customer chooses the plan again.
    }
  },
  clear() {
    try {
      localStorage.removeItem(KEY)
    } catch {
      // Nothing was stored.
    }
  },
}
