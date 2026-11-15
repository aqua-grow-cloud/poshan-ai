import { z } from 'zod'
import { nutritionSchema, recipeCardSchema } from './catalogue'
import type { Schemas } from './contract'

export const adaptableRecipeSchema = z.object({
  recipe: recipeCardSchema,
  conflictingIngredients: z.array(z.string()),
}) satisfies z.ZodType<Schemas['AdaptableRecipeView']>

export const changeSchema = z.object({
  ingredientId: z.string(),
  ingredientName: z.string(),
  replacementIngredientId: z.string().nullish(),
  replacementName: z.string().nullish(),
})

export const adaptationPreviewSchema = z.object({
  recipeId: z.string(),
  recipeName: z.string(),
  changes: z.array(changeSchema),
  before: nutritionSchema,
  after: nutritionSchema,
  dietTagsAfter: z.array(z.enum(['VEGETARIAN', 'VEGAN'])),
}) satisfies z.ZodType<Schemas['AdaptationPreview']>

export type AdaptableRecipe = z.infer<typeof adaptableRecipeSchema>
export type AdaptationChange = z.infer<typeof changeSchema>
export type AdaptationPreview = z.infer<typeof adaptationPreviewSchema>
