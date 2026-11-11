import { useMutation } from '@tanstack/react-query'
import { Button } from '@/components/ui/button'
import { redirectTo } from '@/utils/navigation'
import { endSession } from './api'

export function SignOutButton() {
  const signOut = useMutation({ mutationFn: endSession, onSuccess: (logoutUrl) => redirectTo(logoutUrl) })

  return (
    <div className="flex flex-col items-end gap-1">
      <Button variant="outline" onClick={() => signOut.mutate()} disabled={signOut.isPending}>
        {signOut.isPending ? 'Signing out…' : 'Sign out'}
      </Button>
      {signOut.isError ? (
        <p role="alert" className="text-xs text-danger">
          Could not sign out. Please try again.
        </p>
      ) : null}
    </div>
  )
}
