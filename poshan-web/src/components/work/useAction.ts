import { type QueryKey, useMutation, useQueryClient } from '@tanstack/react-query'

/** Sends a change to the server, then reads again what it may have changed. */
export function useAction<T = void, R = unknown>(
  action: (input: T) => Promise<R>,
  changes: readonly QueryKey[],
  onDone?: (result: R) => void,
) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: action,
    // Without a connection the person hears at once that nothing was sent, instead of waiting for it.
    networkMode: 'always',
    onSuccess: async (result) => {
      await Promise.all(changes.map((queryKey) => queryClient.invalidateQueries({ queryKey })))
      onDone?.(result)
    },
  })
}
