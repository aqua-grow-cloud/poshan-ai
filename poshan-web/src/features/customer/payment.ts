import { useMutation, useQueryClient } from '@tanstack/react-query'
import { redirectTo } from '@/utils/navigation'
import { payOpenWeek, type Subscription, subscriptionsKey } from './api'
import type { PaymentMethod } from './PaymentMethods'

/** Sends the browser to the bank when it has to confirm; says whether it did. */
export function goToBank(subscription: Subscription): boolean {
  const url = subscription.payment?.status === 'ACTION_REQUIRED' ? subscription.payment.actionUrl : null
  if (url) {
    redirectTo(url)
  }
  return Boolean(url)
}

export function usePayment(subscriptionId: string) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (method: PaymentMethod | null) => payOpenWeek(subscriptionId, method),
    onSuccess: (paid, method) => {
      if (method === null || !goToBank(paid)) {
        return queryClient.invalidateQueries({ queryKey: subscriptionsKey })
      }
    },
  })
}
