import json
import tempfile
import unittest
from pathlib import Path

import convert_meals
import kb_extract

HEADER = "[English translation of an automatic Telugu transcript - rough draft; [unclear] marks parts that could not be recovered.]\n\n"
TEXT = ("Morning: soak one teaspoon of fenugreek seeds overnight, crush, boil and strain. "
        "Squeeze in a lemon and add a tablespoon of chia seeds. Have it at 6 o'clock. Send me a picture, then eat. [unclear]")


def source_dir(files):
    folder = Path(tempfile.mkdtemp())
    for name, body in files.items():
        (folder / f"{name}.en.txt").write_text(HEADER + body)
    return folder


def answer(**over):
    meal = {
        "name": "Fenugreek lemon chia drink", "kind": "drink", "time_hint": "6 o'clock",
        "ingredients": [
            {"name": "Fenugreek seeds", "quantity": 1, "unit": "tsp", "preparation": "soaked overnight",
             "quote": "one teaspoon of fenugreek seeds"},
            {"name": "Lemon", "quantity": 1, "unit": "piece", "preparation": None, "quote": "squeeze in a lemon"},
            {"name": "Chia seeds", "quantity": 1, "unit": "tbsp", "preparation": None,
             "quote": "a tablespoon of chia seeds"},
        ],
        "preparation_steps": ["Soak, crush, boil and strain."], "notes": [],
    }
    meal.update(over)
    return {"meals": [meal], "guidance": ["Send a picture before eating."]}


class InventoryTest(unittest.TestCase):
    def test_marks_duplicates_unusable_and_unclear(self):
        folder = source_dir({"a": TEXT, "b": TEXT, "c": "Mostly unintelligible; only a stray 5.", "d": TEXT + " More."})
        by_id = {e["id"]: e for e in kb_extract.inventory(folder)}
        self.assertEqual("usable", by_id["a"]["status"])
        self.assertEqual("duplicate", by_id["b"]["status"])
        self.assertEqual("a", by_id["b"]["duplicate_of"])
        self.assertEqual("unusable", by_id["c"]["status"])
        self.assertEqual(1, by_id["a"]["unclear_markers"])


class VerifyTest(unittest.TestCase):
    def test_a_correct_answer_passes_without_flags(self):
        cleaned, flags = kb_extract.verify(answer(), TEXT)
        self.assertEqual([], flags)
        self.assertTrue(all(i["verified"] for i in cleaned["meals"][0]["ingredients"]))

    def test_an_ingredient_whose_quote_is_not_in_the_text_is_flagged(self):
        invented = answer()
        invented["meals"][0]["ingredients"].append(
            {"name": "Saffron", "quantity": None, "unit": "a pinch", "preparation": None, "quote": "a pinch of saffron"})
        cleaned, flags = kb_extract.verify(invented, TEXT)
        self.assertTrue(any("Saffron" in f and "not found" in f for f in flags))
        saffron = next(i for i in cleaned["meals"][0]["ingredients"] if i["name"] == "Saffron")
        self.assertFalse(saffron["verified"])

    def test_a_quantity_that_is_not_in_its_quote_becomes_not_stated(self):
        wrong = answer()
        wrong["meals"][0]["ingredients"][2]["quantity"] = 5
        cleaned, flags = kb_extract.verify(wrong, TEXT)
        self.assertIsNone(cleaned["meals"][0]["ingredients"][2]["quantity"])
        self.assertTrue(any("quantity 5" in f for f in flags))

    def test_a_meal_without_ingredients_is_dropped(self):
        cleaned, flags = kb_extract.verify(answer(ingredients=[]), TEXT)
        self.assertEqual([], cleaned["meals"])
        self.assertTrue(any("no ingredients" in f for f in flags))


class CleaningTest(unittest.TestCase):
    def test_an_amount_left_in_the_unit_is_moved_to_the_quantity(self):
        for unit, quantity, measure in [("four", 4, "pieces"), ("a teaspoon", 1, "tsp"), ("about one cup", 1, "cup"),
                                        ("two tablespoons", 2, "tbsp"), ("about three or four spoons", 3.5, "spoons")]:
            item = kb_extract.split_amount({"name": "x", "quantity": None, "unit": unit})
            self.assertEqual((quantity, measure), (item["quantity"], item["unit"]), unit)

    def test_vague_units_stay_as_they_are(self):
        for unit in ["as required", "a little", "to taste", "a few", "small"]:
            item = kb_extract.split_amount({"name": "x", "quantity": None, "unit": unit})
            self.assertIsNone(item["quantity"], unit)

    def test_generic_dish_names_and_choices_are_dropped_with_a_flag(self):
        generic = answer(name="Meal 1")
        cleaned, flags = kb_extract.verify(generic, TEXT)
        self.assertEqual([], cleaned["meals"])
        choice = answer()
        choice["meals"][0]["ingredients"][1]["name"] = "Lemon or lime"
        cleaned, flags = kb_extract.verify(choice, TEXT)
        self.assertTrue(any("not a single food" in f for f in flags))


class GroundUnitTest(unittest.TestCase):
    def test_a_measure_not_in_the_quote_becomes_as_required(self):
        item = {"name": "Salt", "quantity": None, "unit": "pinch", "quote": "add salt and pepper"}
        self.assertEqual("as required", kb_extract.ground_unit(item)["unit"])

    def test_a_measure_in_the_quote_or_a_vague_unit_is_kept(self):
        kept = {"name": "Chia", "quantity": None, "unit": "a handful", "quote": "a handful of chia"}
        self.assertEqual("a handful", kb_extract.ground_unit(kept)["unit"])
        vague = {"name": "Salt", "quantity": None, "unit": "to taste", "quote": "salt"}
        self.assertEqual("to taste", kb_extract.ground_unit(vague)["unit"])


class MergeTest(unittest.TestCase):
    def write(self, out, name, meals):
        (out / "meals").mkdir(parents=True, exist_ok=True)
        (out / "meals" / f"{name}.json").write_text(json.dumps({"meals": meals}))

    def meal(self, meal_id, name, ingredients, kind="MEAL"):
        return {"meal_id": meal_id, "name": name, "kind": kind,
                "ingredients": [{"name": i, "quantity": None, "unit": "as required"} for i in ingredients]}

    def test_same_named_dishes_merge_keeping_the_richest_and_listing_the_sources(self):
        out = Path(tempfile.mkdtemp())
        self.write(out, "a", [self.meal("a-1", "Coconut Chutney", ["coconut"])])
        self.write(out, "b", [self.meal("b-1", "coconut chutney", ["coconut", "salt"]),
                              self.meal("b-2", "Coconut chutney", ["coconut"], kind="SIDE_DISH")])

        count, report = kb_extract.merge_meals(out)

        merged = json.loads((out / "merged" / "meals.json").read_text())["meals"]
        self.assertEqual(2, count)  # the side dish of the same name is a different kind
        meal = next(m for m in merged if m["kind"] == "MEAL")
        self.assertEqual("b-1", meal["meal_id"])
        self.assertEqual(["a-1", "b-1"], meal["sources"])
        self.assertTrue(any("2 copies" in line and "2 different ingredient lists" in line for line in report))

    def test_earlier_files_that_only_say_dish_or_drink_still_merge(self):
        out = Path(tempfile.mkdtemp())
        old = {"meal_id": "a-1", "name": "Tea", "category": "drink",
               "ingredients": [{"name": "tea", "quantity": None, "unit": "as required"}]}
        self.write(out, "a", [old])
        kb_extract.merge_meals(out)
        merged = json.loads((out / "merged" / "meals.json").read_text())["meals"]
        self.assertEqual("DRINK", merged[0]["kind"])


class ExtractTest(unittest.TestCase):
    def test_writes_meals_the_converter_can_read_and_skips_what_is_not_usable(self):
        folder = source_dir({"a": TEXT, "b": TEXT, "c": "Mostly unintelligible."})
        out = Path(tempfile.mkdtemp())
        report = kb_extract.run_extract(folder, out, set(), "stub", chat=lambda s, u, schema: answer())
        self.assertEqual(["a.json"], [p.name for p in (out / "meals").iterdir()])
        self.assertTrue(any("b: duplicate of a" in line for line in report))
        self.assertTrue(any("c: unusable" in line for line in report))
        meals = json.loads((out / "meals" / "a.json").read_text())
        self.assertEqual("a-1", meals["meals"][0]["meal_id"])
        self.assertEqual("DRINK", meals["meals"][0]["kind"])
        catalogue, _ = convert_meals.convert(meals)
        self.assertEqual(1, len(catalogue["recipes"]))
        self.assertEqual(["Send a picture before eating."], meals["guidance"])

    def test_a_failing_file_is_reported_and_does_not_stop_the_others(self):
        folder = source_dir({"a": TEXT, "b": TEXT + " Different."})
        calls = []

        def chat(system, user, schema):
            calls.append(1)
            if len(calls) == 1:
                raise ValueError("model went away")
            return answer()

        out = Path(tempfile.mkdtemp())
        report = kb_extract.run_extract(folder, out, set(), "stub", chat=chat)
        self.assertTrue(any("a: extraction failed" in line for line in report))
        self.assertTrue((out / "meals" / "b.json").exists())


if __name__ == "__main__":
    unittest.main()
