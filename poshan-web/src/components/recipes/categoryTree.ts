import type { Category } from '@/services/api/catalogue'

export type CategoryOption = Category & { depth: number }

/** The flat list of a category tree in reading order: each category, then everything under it, by name. */
export function categoryOptions(categories: Category[]): CategoryOption[] {
  const childrenOf = new Map<string | null, Category[]>()
  const known = new Set(categories.map((category) => category.id))
  for (const category of categories) {
    // A category whose parent is missing is shown at the top rather than lost.
    const parent = category.parentId && known.has(category.parentId) ? category.parentId : null
    childrenOf.set(parent, [...(childrenOf.get(parent) ?? []), category])
  }
  const ordered: CategoryOption[] = []
  const walk = (parent: string | null, depth: number) => {
    const children = [...(childrenOf.get(parent) ?? [])].sort((a, b) => a.name.localeCompare(b.name))
    for (const child of children) {
      ordered.push({ ...child, depth })
      walk(child.id, depth + 1)
    }
  }
  walk(null, 0)
  return ordered
}

/** The category and everything under it. Used to stop a category being moved under itself. */
export function subtreeIds(categories: Category[], categoryId: string): Set<string> {
  const ids = new Set<string>([categoryId])
  let grew = true
  while (grew) {
    grew = false
    for (const category of categories) {
      if (category.parentId && ids.has(category.parentId) && !ids.has(category.id)) {
        ids.add(category.id)
        grew = true
      }
    }
  }
  return ids
}
