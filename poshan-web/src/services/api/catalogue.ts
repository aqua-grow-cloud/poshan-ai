import { z } from 'zod'
import type { Schemas } from './contract'

const status = z.enum(['DRAFT', 'REVIEWED', 'PUBLISHED'])
const dietTag = z.enum(['VEGETARIAN', 'VEGAN'])
const difficulty = z.enum(['EASY', 'MEDIUM', 'HARD'])
const kind = z.enum(['MEAL', 'DRINK', 'SNACK_OPTION', 'SIDE_DISH'])
const dietClass = z.enum(['VEGAN', 'VEGETARIAN', 'ANIMAL'])
const nutrient = z.enum(['KCAL', 'PROTEIN', 'CARBS', 'FAT', 'FIBRE'])
const allergen = z.enum([
  'CELERY',
  'CEREALS_CONTAINING_GLUTEN',
  'CRUSTACEANS',
  'EGGS',
  'FISH',
  'LUPIN',
  'MILK',
  'MOLLUSCS',
  'MUSTARD',
  'NUTS',
  'PEANUTS',
  'SESAME',
  'SOYBEANS',
  'SULPHITES',
])

export const nutrientsSchema = z.object({
  kcal: z.number().nullish(),
  proteinG: z.number().nullish(),
  carbsG: z.number().nullish(),
  fatG: z.number().nullish(),
  fibreG: z.number().nullish(),
}) satisfies z.ZodType<Schemas['Nutrients']>

export const nutritionSchema = z.object({
  total: nutrientsSchema,
  perServing: nutrientsSchema,
  missing: z.array(nutrient),
  approximate: z.boolean(),
}) satisfies z.ZodType<Schemas['NutritionResult']>

export const recipeCardSchema = z.object({
  id: z.string(),
  name: z.string(),
  kind,
  cuisine: z.string(),
  difficulty,
  totalMinutes: z.number(),
  servings: z.number(),
  dietTags: z.array(dietTag),
  kcalPerServing: z.number().nullish(),
  approximate: z.boolean(),
  adaptedFrom: z.string().nullish(),
}) satisfies z.ZodType<Schemas['RecipeCardView']>

export const publishedRecipeSchema = z.object({
  id: z.string(),
  name: z.string(),
  description: z.string(),
  cuisine: z.string(),
  prepMinutes: z.number(),
  cookMinutes: z.number(),
  difficulty,
  servings: z.number(),
  dietTags: z.array(dietTag),
  attributeOptionIds: z.array(z.string()),
  ingredients: z.array(
    z.object({
      ingredientName: z.string(),
      quantityG: z.number(),
      quantityEstimated: z.boolean(),
      note: z.string().nullish(),
    }),
  ),
  steps: z.array(z.string()),
  allergens: z.array(allergen),
  nutrition: nutritionSchema,
  adaptedFrom: z.string().nullish(),
}) satisfies z.ZodType<Schemas['PublishedRecipeView']>

export const recipeSummarySchema = z.object({
  id: z.string(),
  key: z.string(),
  name: z.string(),
  kind,
  cuisine: z.string(),
  status,
  servings: z.number(),
  totalMinutes: z.number(),
}) satisfies z.ZodType<Schemas['RecipeSummaryView']>

export const recipeDetailSchema = z.object({
  id: z.string(),
  key: z.string(),
  kind,
  name: z.string(),
  description: z.string(),
  cuisine: z.string(),
  prepMinutes: z.number(),
  cookMinutes: z.number(),
  difficulty,
  servings: z.number(),
  status,
  sourceVideoRef: z.string().nullish(),
  dietTags: z.array(dietTag),
  categoryIds: z.array(z.string()),
  attributeOptionIds: z.array(z.string()),
  ingredients: z.array(
    z.object({
      ingredientId: z.string(),
      ingredientName: z.string(),
      ingredientStatus: status,
      quantityG: z.number(),
      quantityEstimated: z.boolean(),
      note: z.string().nullish(),
    }),
  ),
  steps: z.array(z.string()),
  nutrition: nutritionSchema,
  warnings: z.array(z.string()),
}) satisfies z.ZodType<Schemas['RecipeDetailView']>

export const ingredientSummarySchema = z.object({
  id: z.string(),
  key: z.string(),
  name: z.string(),
  status,
  dietClass,
}) satisfies z.ZodType<Schemas['IngredientSummaryView']>

export const ingredientDetailSchema = z.object({
  id: z.string(),
  key: z.string(),
  name: z.string(),
  germanShelfName: z.string().nullish(),
  purchaseChannel: z.enum(['SUPERMARKET', 'INDIAN_STORE']),
  groceryCategory: z.string(),
  dietClass,
  status,
  allergens: z.array(allergen),
  composition: z
    .object({
      sourceName: z.string(),
      sourceVersion: z.string(),
      sourceRecordRef: z.string(),
      proteinG: z.number().nullish(),
      carbsG: z.number().nullish(),
      fatG: z.number().nullish(),
      fibreG: z.number().nullish(),
    })
    .nullish()
    // The API sends null for "no composition data"; its description only says the field is optional.
    .transform((composition) => composition ?? undefined),
  warnings: z.array(z.string()),
}) satisfies z.ZodType<Schemas['IngredientDetailView']>

export const categorySchema = z.object({
  id: z.string(),
  name: z.string(),
  parentId: z.string().nullish(),
  recipeCount: z.number(),
}) satisfies z.ZodType<Schemas['CategoryView']>

export const attributeKind = z.enum(['SINGLE', 'MULTI', 'YES_NO'])

export const attributeClassSchema = z.object({
  id: z.string(),
  name: z.string(),
  categoryIds: z.array(z.string()),
  attributes: z.array(
    z.object({
      id: z.string(),
      name: z.string(),
      kind: attributeKind,
      options: z.array(z.object({ id: z.string(), label: z.string() })),
    }),
  ),
}) satisfies z.ZodType<Schemas['AttributeClassView']>

export const importReportSchema = z.object({
  applied: z.boolean(),
  ingredientsCreated: z.number(),
  ingredientsUpdated: z.number(),
  recipesCreated: z.number(),
  recipesUpdated: z.number(),
  problems: z.array(z.string()),
}) satisfies z.ZodType<Schemas['ImportReport']>

export type ReviewStatus = z.infer<typeof recipeSummarySchema>['status']
export type Nutrients = z.infer<typeof nutrientsSchema>
export type Nutrition = z.infer<typeof nutritionSchema>
export type RecipeKind = z.infer<typeof kind>
export type RecipeCard = z.infer<typeof recipeCardSchema>
export type PublishedRecipe = z.infer<typeof publishedRecipeSchema>
export type RecipeSummary = z.infer<typeof recipeSummarySchema>
export type RecipeDetail = z.infer<typeof recipeDetailSchema>
export type IngredientSummary = z.infer<typeof ingredientSummarySchema>
export type IngredientDetail = z.infer<typeof ingredientDetailSchema>
export type Category = z.infer<typeof categorySchema>
export type AttributeKind = z.infer<typeof attributeKind>
export type AttributeClass = z.infer<typeof attributeClassSchema>
export type Attribute = AttributeClass['attributes'][number]
export type ImportReport = z.infer<typeof importReportSchema>
