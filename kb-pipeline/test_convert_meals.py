import json
import unittest
from pathlib import Path

import convert_meals

HERE = Path(__file__).resolve().parent


class ConvertMealsTest(unittest.TestCase):
    def setUp(self):
        self.catalogue, self.report = convert_meals.convert(
            json.loads((HERE / "samples" / "meals-sample.json").read_text()))
        self.recipes = {r["name"]: r for r in self.catalogue["recipes"]}

    def line(self, recipe, ingredient):
        return next(l for l in self.recipes[recipe]["ingredients"] if l["ingredientKey"] == ingredient)

    def test_five_recipes_and_the_empty_one_is_reported(self):
        self.assertEqual(5, len(self.recipes))
        self.assertTrue(any("Herbal Tea" in s for s in self.report["skipped_meals"]))

    def test_countable_units_multiply(self):
        self.assertEqual(3.6, self.line("Dry Fruit and Apple Smoothie", "almonds")["quantityG"])
        self.assertEqual(45, self.line("Dry Fruit and Apple Smoothie", "apple")["quantityG"])
        self.assertEqual(0.4, self.line("Ginger Cinnamon Tulsi Lemon Drink", "cloves")["quantityG"])
        self.assertEqual(30, self.line("Mint Coconut Chutney", "curd")["quantityG"])

    def test_vague_amounts_keep_a_baseline_and_the_adjust_note(self):
        line = self.line("Black Chana Oats Dosa", "black-chana")
        self.assertEqual(40, line["quantityG"])
        self.assertTrue(line["estimated"])
        self.assertIn("adjust to taste", line["note"])

    def test_water_is_left_out_and_every_line_is_estimated_and_positive(self):
        for recipe in self.catalogue["recipes"]:
            for l in recipe["ingredients"]:
                self.assertNotEqual("water", l["ingredientKey"])
                self.assertTrue(l["estimated"])
                self.assertGreater(l["quantityG"], 0)

    def test_ingredients_are_defined_once_with_diet_and_allergens_and_no_composition(self):
        keys = [i["key"] for i in self.catalogue["ingredients"]]
        self.assertEqual(len(keys), len(set(keys)))
        curd = next(i for i in self.catalogue["ingredients"] if i["key"] == "curd")
        self.assertEqual("VEGETARIAN", curd["dietClass"])
        self.assertEqual(["MILK"], curd["allergens"])
        self.assertTrue(all("composition" not in i for i in self.catalogue["ingredients"]))

    def test_unknown_unit_and_unknown_ingredient_are_reported_not_guessed(self):
        data = {"meals": [{"meal_id": "X", "name": "T", "servings": 1,
                           "ingredients": [{"name": "Ginger", "quantity": 2, "unit": "cups"},
                                           {"name": "Mystery", "quantity": 1, "unit": "inch"},
                                           {"name": "Salt", "quantity": None, "unit": "as required"}],
                           "preparation_steps": ["Do it."]}]}
        catalogue, report = convert_meals.convert(data)
        self.assertEqual(1, len(catalogue["recipes"][0]["ingredients"]))
        self.assertEqual(2, len(report["left_out_lines"]))

    def test_existing_ingredients_are_used_but_not_defined_again(self):
        catalogue, report = convert_meals.convert(
            json.loads((HERE / "samples" / "meals-sample.json").read_text()), existing=["salt", "onion"])
        keys = {i["key"] for i in catalogue["ingredients"]}
        self.assertNotIn("salt", keys)
        self.assertNotIn("onion", keys)
        used = {l["ingredientKey"] for r in catalogue["recipes"] for l in r["ingredients"]}
        self.assertIn("salt", used)
        self.assertEqual(["onion", "salt"], report["reused"])


class MealPlanLayoutTest(unittest.TestCase):
    def setUp(self):
        self.catalogue, self.report = convert_meals.convert(
            json.loads((HERE / "samples" / "mealplan-sample.json").read_text()))
        self.recipes = {r["name"]: r for r in self.catalogue["recipes"]}

    def line(self, recipe, key):
        return next(l for l in self.recipes[recipe]["ingredients"] if l["ingredientKey"] == key)

    def test_side_dishes_become_their_own_recipes_and_empty_ones_are_reported(self):
        self.assertEqual(11, len(self.recipes))
        self.assertIn("Homemade Egg Curry", self.recipes)
        self.assertTrue(any("Raita" in s for s in self.report["skipped_meals"]))

    def test_or_takes_the_first_and_notes_the_rest(self):
        note = self.line("Fenugreek Lemon Chia Seed Drink", "wheatgrass-powder")["note"]
        self.assertIn("Moringa leaf powder", note)
        self.assertIn("quinoa", self.line("Vegetable Egg Fried Rice with Egg Curry", "cooked-rice")["note"].lower())

    def test_a_range_uses_its_middle_and_aliases_join_one_ingredient(self):
        self.assertEqual(63, self.line("Vegetable Egg Fried Rice with Egg Curry", "cooked-rice")["quantityG"])
        keys = {i["key"] for i in self.catalogue["ingredients"]}
        self.assertIn("tomato", keys)
        self.assertNotIn("tomatoes", keys)
        self.assertNotIn("cashew-nuts", keys)

    def test_eggs_and_dairy_carry_diet_and_allergens(self):
        by = {i["key"]: i for i in self.catalogue["ingredients"]}
        self.assertEqual(["EGGS"], by["whole-egg"]["allergens"])
        self.assertEqual(["PEANUTS"], by["peanut-butter"]["allergens"])

    def test_preparation_is_kept_in_the_note(self):
        self.assertIn("thinly sliced", self.line("Sweet Potato Vegetable and Egg Bowl", "sweet-potato")["note"])

    def test_nothing_was_left_out_but_water(self):
        self.assertEqual([], [s for s in self.report["left_out_lines"] if "skipped on purpose" not in s])


class KindTest(unittest.TestCase):
    def convert(self, meals):
        return convert_meals.convert({"meals": meals})

    def test_a_snack_option_without_steps_is_imported_and_carries_its_kind(self):
        catalogue, report = self.convert([{
            "meal_id": "s1", "name": "Roasted moong dal", "kind": "SNACK_OPTION", "servings": 1,
            "ingredients": [{"name": "Salt", "quantity": None, "unit": "as required"}], "preparation_steps": []}])
        self.assertEqual("SNACK_OPTION", catalogue["recipes"][0]["kind"])
        self.assertEqual([], catalogue["recipes"][0]["steps"])
        self.assertEqual([], report["skipped_meals"])

    def test_a_meal_without_steps_is_still_skipped_and_the_kind_defaults_to_meal(self):
        catalogue, report = self.convert([
            {"meal_id": "m1", "name": "Plain", "servings": 1,
             "ingredients": [{"name": "Salt", "quantity": None, "unit": "as required"}], "preparation_steps": []},
            {"meal_id": "m2", "name": "Cooked", "servings": 1,
             "ingredients": [{"name": "Salt", "quantity": None, "unit": "as required"}], "preparation_steps": ["Cook."]}])
        self.assertEqual(["MEAL"], [r["kind"] for r in catalogue["recipes"]])
        self.assertEqual(1, len(report["skipped_meals"]))

    def test_long_unit_names_find_their_grams(self):
        catalogue, _ = self.convert([{
            "meal_id": "m1", "name": "Oats", "servings": 1,
            "ingredients": [{"name": "Oats", "quantity": 2, "unit": "tablespoons"},
                            {"name": "Peanut butter", "quantity": 1, "unit": "teaspoon"}],
            "preparation_steps": ["Mix."]}])
        grams = {l["ingredientKey"]: l["quantityG"] for l in catalogue["recipes"][0]["ingredients"]}
        self.assertEqual({"oats": 12, "peanut-butter": 5}, grams)


if __name__ == "__main__":
    unittest.main()
