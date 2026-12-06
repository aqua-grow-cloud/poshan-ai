# How a nutrition clinic groups meals: notes from the V Sparkel blog

Source: https://www.vsparkel.com/blog.html (Vineela's Sparkel Wellness Center, Hyderabad). Read on 2026-12-06.

## Scope and trust

- The blog has about 70 posts. I read 10: meal plans for healing, regional variations in Indian diets, macronutrient balance, seasonal foods, meal timings, plant-based diets, the Mediterranean diet, balanced breakfast, Indian lunches, and meal plans for clients.
- It is a clinic's marketing blog. It has no SAP Hybris or product-data modelling content. The posts carry no citations, so treat the claims as the clinic's opinion, not evidence. Nutrition values still come from the nutrition engine, never from this text.
- A second pass covered 19 more posts: healthy Indian dinners, ideal Indian breakfast, light nutrient-dense dinners, blood sugar, bones and joints, gut health, digestive healing, morning energy, chronic fatigue, heart health, joint inflammation, protein/fibre/fats, workout meals, summer diet, food as medicine, skin and hair, cold and fever, stress relief, and a 30-day plan. I read only the opening part of each (roughly the first 1,300 characters), so the notes below are the main themes, not full coverage.

## The groupings the blog uses

| Way of grouping | Values the blog names | Fits our model as |
|---|---|---|
| Meal of the day | Breakfast (before 9 a.m.), lunch (12:00 to 13:30), dinner (light, before 8 p.m.) | Category or attribute `Meal of the day` (we already have slots) |
| Region | North (wheat, dairy), South (rice, lentils, coconut, fermented), East (rice, fish), West (millets such as jowar and bajra, vegetarian Gujarat); also by state | Category tree: region, then state |
| Diet style | Plant-based, Mediterranean, vegetarian, non-vegetarian | Single-choice attribute `Diet style` (overlaps `dietTags`) |
| Purpose | Gut-healing, anti-inflammatory, hormone and thyroid balance, recovery after fever, weight loss, steady energy | Multi-choice attribute `Suited for` |
| Season | Warm months: cooling fruit. Cold months: warming produce | Single-choice attribute `Season` |
| Macro emphasis | High-protein, fibre-rich, healthy fats, quick carbohydrates | Multi-choice attribute `Rich in` |
| Plate composition | Grain, protein (lentils, paneer, eggs, curd), vegetables, healthy fat (ghee, nuts) | Derived from ingredients, not set by hand |
| Avoid when recovering | Fried or oily, processed, sugary, aerated drinks and caffeine, very spicy, heavy or greasy | Yes/no attributes such as `Fried`, `Very spicy` |

## Examples the blog gives

- Gut-healing: bone broth, khichdi, stews, curd rice.
- Anti-inflammatory: turmeric dishes, leafy greens, berries, herbal teas.
- Fever recovery: warm soups, boiled vegetables, rice-based dishes.
- Balanced breakfast: oats, eggs, fruit, nuts, yogurt, sprouts, millets, poha, idli with sambar.
- Balanced lunch: rice or roti, lentils, a vegetable side, curd.

## Further groupings from the second pass

| Way of grouping | Values the blog names | Fits our model as |
|---|---|---|
| Health goal or condition | Blood sugar (low glycaemic index: whole grains, vegetables), heart (Mediterranean or DASH patterns, low sodium), bones and joints (calcium, vitamin D, magnesium), gut and digestion (ginger, fennel, yogurt), skin and hair, stress relief, chronic fatigue, cold and flu | Extra values for the multi-choice `Suited for` |
| Around exercise | Pre-workout (fuel) and post-workout (recovery) meals | Value on `Suited for`, or a single-choice `Timing` |
| Weight management | Meals built from protein, fibre and healthy fats; light dinners; summer plans of fruit, salads and hydration | `Suited for`, `Rich in`, `Season` |
| Dinner character | Light, early, moderate oil, dal with vegetables or millets, ready in under 30 minutes | Yes/no `Light`, and prep time we already store |
| Cooking effort | Under 30 minutes, pantry staples, budget-friendly | Already covered by prep and cook minutes |

Notes: the glycaemic index idea (low-GI foods) would need real data per ingredient, so it should stay out of attributes unless the nutrition engine supplies it. The heart and blood-sugar posts describe health benefits; Poshan AI should not make medical claims, so labels should say what a meal is (for example "Low sodium"), not what it treats.

## What this suggests for Poshan AI

These are proposals, not decisions. The owner decides which to adopt.

1. Region and meal of the day fit the category tree (browsing by place). Diet style, purpose, season and macro emphasis fit attributes (filtering), which matches the split we already built.
2. A starter set of attribute classes could be: `Suited for` (multi), `Season` (single), `Rich in` (multi), and a yes/no class for foods to go easy on during recovery.
3. `Diet style` overlaps `dietTags`. Check before adding it so the same fact isn't stored twice.
4. Import can already set all of these once the classes exist, through the `attributes` field in the import file.
