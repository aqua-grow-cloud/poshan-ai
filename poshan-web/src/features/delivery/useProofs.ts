import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect } from 'react'
import { useSession } from '@/features/authentication'
import { deliveryKey, sendProof } from './api'
import { type AtTheDoor, forget, isRefusal, sendAll, store, waiting } from './proofQueue'

const TRY_AGAIN_MS = 30_000
const proofsKey = (owner: string) => ['proofs', owner] as const

function useOwner() {
  const state = useSession()
  return state.status === 'signed-in' ? state.session.loginId : ''
}

/** What this person's phone still has to send. */
export function useWaitingProofs(): AtTheDoor[] {
  const owner = useOwner()
  // This reads the phone, not the network, so it also works without a connection.
  const query = useQuery({ queryKey: proofsKey(owner), queryFn: () => waiting(owner), networkMode: 'always' })
  return query.data ?? []
}

/** Sends stored proofs: at once, when the connection comes back, and every now and then. */
export function useSendProofs(organisationId: string) {
  const owner = useOwner()
  const queryClient = useQueryClient()
  const hasUnsent = useWaitingProofs().some((proof) => proof.refused === undefined)
  const { mutate, isPending } = useMutation({
    mutationFn: () => sendAll(owner, (proof) => sendProof(proof, true)),
    networkMode: 'always',
    // One at a time, also when two pages ask for it.
    scope: { id: 'proofs' },
    onSettled: () => {
      void queryClient.invalidateQueries({ queryKey: proofsKey(owner) })
      void queryClient.invalidateQueries({ queryKey: deliveryKey(organisationId) })
    },
  })
  useEffect(() => {
    if (!hasUnsent) {
      return
    }
    const send = () => mutate()
    window.addEventListener('online', send)
    const timer = setInterval(send, TRY_AGAIN_MS)
    return () => {
      window.removeEventListener('online', send)
      clearInterval(timer)
    }
  }, [hasUnsent, mutate])
  return { send: () => mutate(), isSending: isPending }
}

/** Forgets a proof that the server refused, so that the driver records the stop again. */
export function useForgetProof() {
  const owner = useOwner()
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (stopId: string) => forget(owner, stopId),
    networkMode: 'always',
    onSettled: () => queryClient.invalidateQueries({ queryKey: proofsKey(owner) }),
  })
}

type NewProof = Omit<AtTheDoor, 'owner' | 'at' | 'refused'>

/**
 * Saves the proof on the phone first, then sends it. Without a connection it stays there; when the server refuses it,
 * the driver is still at the door and sees why.
 */
export function useProve(organisationId: string, onDone: () => void) {
  const owner = useOwner()
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: async (input: NewProof) => {
      const proof: AtTheDoor = { ...input, owner, at: new Date().toISOString() }
      const isStored = await store(proof).then(
        () => true,
        () => false,
      )
      try {
        await sendProof(proof, false)
      } catch (error) {
        if (isStored && !isRefusal(error)) {
          return
        }
        if (isStored) {
          await forget(owner, proof.stopId)
        }
        throw error
      }
      if (isStored) {
        await forget(owner, proof.stopId)
      }
    },
    networkMode: 'always',
    scope: { id: 'proofs' },
    onSuccess: async () => {
      await queryClient.invalidateQueries({ queryKey: proofsKey(owner) })
      // Not awaited: without a connection this waits until there is one.
      void queryClient.invalidateQueries({ queryKey: deliveryKey(organisationId) })
      onDone()
    },
  })
}
