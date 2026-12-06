import { z } from 'zod'
import { apiCommand, apiRequest } from '@/services/api/client'
import { attributeClassSchema, categorySchema, type RecipeCard, recipeCardSchema, publishedRecipeSchema } from '@/services/api/catalogue'

export type RecipeFilters = { q: string; cuisine: string; diet: '' | 'VEGETARIAN' | 'VEGAN'; maxMinutes: string; category: string; attributes: string[] }

export const NO_FILTERS: RecipeFilters = { q: '', cuisine: '', diet: '', maxMinutes: '', category: '', attributes: [] }

function queryString(filters: RecipeFilters): string {
  const params = new URLSearchParams()
  if (filters.q.trim()) params.set('q', filters.q.trim())
  if (filters.cuisine.trim()) params.set('cuisine', filters.cuisine.trim())
  if (filters.diet) params.set('diet', filters.diet)
  if (filters.category) params.set('category', filters.category)
  filters.attributes.forEach((optionId) => params.append('attribute', optionId))
  const minutes = Number.parseInt(filters.maxMinutes, 10)
  if (Number.isFinite(minutes) && minutes > 0) params.set('maxMinutes', String(minutes))
  const text = params.toString()
  return text ? `?${text}` : ''
}

export const searchRecipes = (filters: RecipeFilters, signal?: AbortSignal): Promise<RecipeCard[]> =>
  apiRequest(`/api/v1/recipes${queryString(filters)}`, z.array(recipeCardSchema), { signal })

export const fetchRecipe = (recipeId: string, signal?: AbortSignal) =>
  apiRequest(`/api/v1/recipes/${recipeId}`, publishedRecipeSchema, { signal })

/** Deletes one of the person's own adapted recipes; it also leaves their plans. */
export const deleteAdaptedRecipe = (recipeId: string) =>
  apiCommand(`/api/v1/me/adaptations/${recipeId}`, { method: 'DELETE' })

/** The category tree, counting published recipes. */
export const fetchCategories = (signal?: AbortSignal) =>
  apiRequest('/api/v1/categories', z.array(categorySchema), { signal })

/** The attribute classes with their values: what recipes can be filtered and described by. */
export const fetchAttributeClasses = (signal?: AbortSignal) =>
  apiRequest('/api/v1/attribute-classes', z.array(attributeClassSchema), { signal })
