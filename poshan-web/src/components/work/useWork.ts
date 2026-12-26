import { useQuery } from '@tanstack/react-query'
import { fetchWork } from '@/services/api/work'

export const workKey = ['work'] as const

/** The organisations the signed-in person works for and their staff permissions. */
export const useWork = () => useQuery({ queryKey: workKey, queryFn: ({ signal }) => fetchWork(signal) })
