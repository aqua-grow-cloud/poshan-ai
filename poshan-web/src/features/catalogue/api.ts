import { z } from 'zod'
import { apiRequest } from '@/services/api/client'
import {
  type AttributeKind,
  attributeClassSchema,
  categorySchema,
  type ImportReport,
  type IngredientDetail,
  ingredientDetailSchema,
  ingredientSummarySchema,
  importReportSchema,
  type RecipeDetail,
  recipeDetailSchema,
  recipeSummarySchema,
  type ReviewStatus,
} from '@/services/api/catalogue'

const base = '/api/v1/operator'
const suffix = (status: ReviewStatus | '') => (status ? `?status=${status}` : '')

/** A refused import answers 422 with the full list of problems; that report is the answer, not an error. */
export const importCatalogue = (file: unknown): Promise<ImportReport> =>
  apiRequest(`${base}/catalogue/import`, importReportSchema, { method: 'POST', body: file, alsoAccept: [422] })

export const listRecipes = (status: ReviewStatus | '', signal?: AbortSignal) =>
  apiRequest(`${base}/recipes${suffix(status)}`, z.array(recipeSummarySchema), { signal })

export const listIngredients = (status: ReviewStatus | '', signal?: AbortSignal) =>
  apiRequest(`${base}/ingredients${suffix(status)}`, z.array(ingredientSummarySchema), { signal })

export const fetchRecipeForReview = (recipeId: string, signal?: AbortSignal): Promise<RecipeDetail> =>
  apiRequest(`${base}/recipes/${recipeId}`, recipeDetailSchema, { signal })

export const fetchIngredientForReview = (ingredientId: string, signal?: AbortSignal): Promise<IngredientDetail> =>
  apiRequest(`${base}/ingredients/${ingredientId}`, ingredientDetailSchema, { signal })

export const moveRecipe = (recipeId: string, status: ReviewStatus): Promise<RecipeDetail> =>
  apiRequest(`${base}/recipes/${recipeId}/status`, recipeDetailSchema, { method: 'POST', body: { status } })

export const moveIngredient = (ingredientId: string, status: ReviewStatus): Promise<IngredientDetail> =>
  apiRequest(`${base}/ingredients/${ingredientId}/status`, ingredientDetailSchema, { method: 'POST', body: { status } })

/** All or none: when any ingredient cannot make the move, the answer is a 409 naming it and nothing changes. */
export const moveIngredients = (ingredientIds: string[], status: ReviewStatus) =>
  apiRequest(`${base}/ingredients/status`, z.array(ingredientSummarySchema), {
    method: 'POST',
    body: { ids: ingredientIds, status },
  })

export const listCategories = (signal?: AbortSignal) =>
  apiRequest(`${base}/categories`, z.array(categorySchema), { signal })

/** Each of these answers with the whole tree as it is afterwards. */
export const createCategory = (name: string, parentId: string | null) =>
  apiRequest(`${base}/categories`, z.array(categorySchema), { method: 'POST', body: { name, parentId } })

export const updateCategory = (categoryId: string, name: string, parentId: string | null) =>
  apiRequest(`${base}/categories/${categoryId}`, z.array(categorySchema), { method: 'PUT', body: { name, parentId } })

export const deleteCategory = (categoryId: string) =>
  apiRequest(`${base}/categories/${categoryId}`, z.array(categorySchema), { method: 'DELETE' })

export const classifyRecipe = (recipeId: string, categoryIds: string[]): Promise<RecipeDetail> =>
  apiRequest(`${base}/recipes/${recipeId}/categories`, recipeDetailSchema, { method: 'PUT', body: { categoryIds } })

const classes = z.array(attributeClassSchema)

export const createAttributeClass = (name: string, categoryIds: string[]) =>
  apiRequest(`${base}/attribute-classes`, classes, { method: 'POST', body: { name, categoryIds } })

export const updateAttributeClass = (classId: string, name: string, categoryIds: string[]) =>
  apiRequest(`${base}/attribute-classes/${classId}`, classes, { method: 'PUT', body: { name, categoryIds } })

export const deleteAttributeClass = (classId: string) =>
  apiRequest(`${base}/attribute-classes/${classId}`, classes, { method: 'DELETE' })

export const createAttribute = (classId: string, name: string, kind: AttributeKind, labels: string[]) =>
  apiRequest(`${base}/attribute-classes/${classId}/attributes`, classes, { method: 'POST', body: { name, kind, labels } })

/** An option with an id keeps that value (renamed); one without is new; one left out is removed. */
export const updateAttribute = (attributeId: string, name: string, options: { id?: string; label: string }[]) =>
  apiRequest(`${base}/attributes/${attributeId}`, classes, { method: 'PUT', body: { name, options } })

export const deleteAttribute = (attributeId: string) =>
  apiRequest(`${base}/attributes/${attributeId}`, classes, { method: 'DELETE' })

export const describeRecipe = (recipeId: string, optionIds: string[]): Promise<RecipeDetail> =>
  apiRequest(`${base}/recipes/${recipeId}/attributes`, recipeDetailSchema, { method: 'PUT', body: { optionIds } })
