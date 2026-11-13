import { useQuery } from '@tanstack/react-query'
import { fetchMyFamily } from '@/services/api/families'

/** The signed-in person's family, or `null` data when they are not in one. */
export function useMyFamily() {
  return useQuery({ queryKey: ['family'], queryFn: ({ signal }) => fetchMyFamily(signal) })
}
