# kb-pipeline

Offline tools for the knowledge base. Nothing here runs in the cluster or in CI, and nothing here produces nutrition values.

## convert_meals.py

Turns a meals file from another pipeline into the catalogue import file (`formatVersion` 1) that the operator uploads on the import screen. Two layouts are read: `{"meals": [...]}` and `{"mealPlan": {"schedule": [...]}}` (side dishes under `accompaniments` become recipes of their own).

```bash
python3 convert_meals.py samples/mealplan-sample.json out --existing salt,onion,tomato
```

It writes `out/catalogue.json` and `out/report.md`. The report lists meals not imported, ingredient lines left out, fields filled with defaults, and every estimated gram value. Everything imports as DRAFT.

- `unit-grams.json`: grams per unit for each ingredient. All values are estimates; every line that uses one is flagged `estimated`. "As required", "a little", "a few", "to taste" and similar keep a baseline weight and a note to adjust to taste.
- `ingredient-attributes.json`: purchase channel, grocery category, diet class and allergens per ingredient name, plus spelling aliases.
- A line whose ingredient or unit is missing from these files is left out and reported, never guessed.
- `--existing KEY,KEY`: ingredients already published in the catalogue. They are used by recipes but not written to the file, because the importer refuses to change a published ingredient.
- Ingredients carry no composition, so they show "not available" until sourced values (USDA FoodData Central) are loaded.

Tests: `PYTHONPATH=. python3 -m unittest test_convert_meals`

## kb_extract.py

Reads transcripts (`*.en.txt`, English translations of audio with `[unclear]` markers) and writes "meals" files for `convert_meals.py`. It uses a local Ollama model (default `qwen3:8b`); nothing leaves the machine and the model never supplies nutrition.

```bash
python3 kb_extract.py inventory SOURCE_DIR out-extract     # usable, duplicate and unusable transcripts
python3 kb_extract.py extract SOURCE_DIR out-extract [--only ID,ID] [--model NAME]
python3 kb_extract.py merge out-extract                    # merge same-named dishes into out-extract/merged/meals.json
python3 convert_meals.py out-extract/merged/meals.json out-catalogue --existing salt,onion
```

- Each item has a kind: `MEAL`, `DRINK`, `SNACK_OPTION` (a food to eat when hungry, may have no steps) or `SIDE_DISH`.
- Everything the model says is checked against the transcript: an ingredient whose quote is not in the text is flagged, a quantity or unit the quote does not support is dropped to "as required".
- The output is a draft for a person to review: the model names and classifies some items wrongly, and steps are the transcript's own fragments.
- Tests: `PYTHONPATH=. python3 -m unittest test_kb_extract test_convert_meals`
