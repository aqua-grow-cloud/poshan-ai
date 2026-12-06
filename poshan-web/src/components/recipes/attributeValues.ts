import type { AttributeClass } from '@/services/api/catalogue'

/** The values of a recipe grouped by class and attribute, in the order the operator set them up. */
export function describedValues(classes: AttributeClass[], optionIds: string[]) {
  const chosen = new Set(optionIds)
  return classes
    .map((attributeClass) => ({
      id: attributeClass.id,
      name: attributeClass.name,
      attributes: attributeClass.attributes
        .map((attribute) => ({
          id: attribute.id,
          name: attribute.name,
          labels: attribute.options.filter((option) => chosen.has(option.id)).map((option) => option.label),
        }))
        .filter((attribute) => attribute.labels.length > 0),
    }))
    .filter((attributeClass) => attributeClass.attributes.length > 0)
}
