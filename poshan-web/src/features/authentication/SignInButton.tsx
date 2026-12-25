import type { ComponentProps } from 'react'
import { Button } from '@/components/ui/button'
import { redirectTo } from '@/utils/navigation'
import { LOGIN_URL } from './api'

/** Starts signing in, which leaves the app for the sign-in system. */
export function SignInButton(props: Pick<ComponentProps<typeof Button>, 'size' | 'variant'>) {
  return (
    <Button {...props} onClick={() => redirectTo(LOGIN_URL)}>
      Sign in
    </Button>
  )
}
