# To do

Work agreed but not started. Each item says why it waits. Move an item into a milestone plan when it is picked up.

## Meal plan day view

The first day-view change (one chosen day as a grid of meal cards, ingredients and steps per card, day totals in the bottom row) uses the four existing slots and no photos. These follow it:

- **More slots and times of day.** The reference layout has morning drink, breakfast, main meal (11:00), a drink with the meal, snack (16:00), dinner (19:00) and an evening juice, each with a time. The app has four fixed slots (breakfast, lunch, dinner, snack) and no times. Needs: new slots and a time per slot in the data model (a new Flyway migration), the plan API and its OpenAPI file, the AI planner's slot rules and checks, the day-view time badges, and the import file if recipes should name the slot they suit.
- **Photos for recipes.** The reference layout shows a photo per dish. The app stores no images. Needs: where images live and who may upload them, a field on the recipe and in the import file, the licence of each image, and the card showing the photo with a fallback when there is none.
- **Drinks and side dishes in a plan.** Recipes can now be a `DRINK` or a `SIDE_DISH` (migration `V10`), and the import accepts them, but no slot takes them, so they are browse-only. They need the extra slots above and, for side dishes, the link to a meal below.
- **Side dishes.** The reference layout puts side-dish cards (egg curry, raita, cucumber salad, and so on) under the main meal. The app has no side dishes. Needs: a way to attach recipes to a meal entry as accompaniments, their effect on the day's nutrition, the AI planner's treatment of them, and the import file. The converter in `kb-pipeline/` already turns accompaniments into recipes of their own, so the recipes exist; only the link to a meal is missing.

## From the same layout, not asked for yet

- **Hydration, sleep and "if hungry" tiles.** No data for them in the app.
