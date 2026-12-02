#!/usr/bin/env python3
"""Turns a "meals" file from another pipeline into the Poshan AI catalogue import file (formatVersion 1).

Usage: python3 convert_meals.py INPUT.json OUTPUT_DIR [--cuisine Indian] [--difficulty EASY] [--existing salt,onion]

Writes OUTPUT_DIR/catalogue.json and OUTPUT_DIR/report.md. Nothing here produces nutrition: ingredients are written
without composition (shown as "not available" until sourced values are added). Every gram value comes from
unit-grams.json and is flagged estimated. Whatever cannot be converted is left out and listed in the report.
"""
import argparse
import json
import re
from pathlib import Path

HERE = Path(__file__).resolve().parent
MAX_NOTE = 200


def slug(text):
    return re.sub(r"[^a-z0-9]+", "-", text.lower()).strip("-")[:80]


def norm(text):
    return (text or "").strip().lower()


def load_tables():
    grams = json.loads((HERE / "unit-grams.json").read_text())
    data = json.loads((HERE / "ingredient-attributes.json").read_text())
    attrs = dict(data["ingredients"])
    attrs["_aliases"] = data.get("aliases", {})
    return grams, attrs


def normalise(data):
    """Brings both known layouts to one: a list of meals with ingredients and steps.

    Layout A: {"meals": [...]} (meal_id, preparation_steps). Layout B: {"mealPlan": {"schedule": [...]}} where each
    entry has "preparation" and may hold "accompaniments", which become recipes of their own."""
    if "meals" in data:
        return data["meals"], False
    meals = []

    def take(entry):
        meals.append({
            "meal_id": entry.get("id", ""),
            "name": entry.get("name", ""),
            "servings": entry.get("servings"),
            "ingredients": entry.get("ingredients", []),
            "preparation_steps": entry.get("preparation", []),
            "preparation_notes": entry.get("preparation_notes", []),
        })
        for side in entry.get("accompaniments", []):
            take(side)

    for entry in data.get("mealPlan", {}).get("schedule", []):
        take(entry)
    return meals, True


KINDS = {"MEAL", "DRINK", "SNACK_OPTION", "SIDE_DISH"}
UNIT_ALIASES = {"teaspoon": "tsp", "teaspoons": "tsp", "tablespoon": "tbsp", "tablespoons": "tbsp", "spoon": "spoons",
                "as needed": "as required", "glasses": "glass", "slices": "slice", "pieces": "piece", "cups": "cup"}


def parse_quantity(qty):
    """A number, a range like "4-5" (its middle), or None."""
    if isinstance(qty, str):
        parts = [float(x) for x in re.findall(r"\d+(?:\.\d+)?", qty)]
        return sum(parts) / len(parts) if parts else None
    return qty


def convert(meals_file, cuisine="Indian", difficulty="EASY", tables=None, existing=()):
    grams, attrs = tables or load_tables()
    unit_table = {norm(k): {norm(u): g for u, g in v.items()} for k, v in grams["grams_per_unit"].items()}
    aliases = {norm(k): v for k, v in attrs.get("_aliases", {}).items()}
    attr_table = {norm(k): v for k, v in attrs.items() if k != "_aliases"}
    skip = {norm(x) for x in grams.get("skip", [])}
    adjustable = {norm(x) for x in grams.get("adjustable_units", [])}
    adjust_note = grams["adjustable_note"]

    report = {"skipped_meals": [], "left_out_lines": [], "defaults": [], "estimated": [], "duplicates": []}
    ingredients, recipes = {}, []
    existing = {slug(k) for k in existing}

    meal_list, _ = normalise(meals_file)
    for meal in meal_list:
        name = meal.get("name", "").strip()
        label = f"{meal.get('meal_id', '?')} {name}"
        steps = [s for s in meal.get("preparation_steps", []) if s and s.strip()]
        lines, seen = [], set()
        for item in meal.get("ingredients", []):
            names = re.split(r"\s+OR\s+", item.get("name", "").strip())
            ing, unit, qty = names[0], norm(item.get("unit")), parse_quantity(item.get("quantity"))
            ing = aliases.get(norm(ing), ing)
            alternatives = names[1:] + [o for o in item.get("options", []) if norm(o) != norm(ing)]
            if norm(ing) in skip:
                report["left_out_lines"].append(f"{label}: {ing} (skipped on purpose)")
                continue
            attr = attr_table.get(norm(ing))
            per_unit = unit_table.get(norm(ing), {}).get(unit)
            if per_unit is None:
                unit = UNIT_ALIASES.get(unit, unit)
                per_unit = unit_table.get(norm(ing), {}).get(unit)
            if per_unit is None and unit in UNIT_ALIASES.values():  # the table may use the long form
                for long_form, short in UNIT_ALIASES.items():
                    if short == unit and unit_table.get(norm(ing), {}).get(long_form) is not None:
                        per_unit = unit_table[norm(ing)][long_form]
                        break
            if attr is None:
                report["left_out_lines"].append(f"{label}: {ing}: no entry in ingredient-attributes.json")
                continue
            if per_unit is None:
                report["left_out_lines"].append(f"{label}: {ing}: no grams for unit '{unit}' in unit-grams.json")
                continue
            if norm(ing) in seen:
                report["duplicates"].append(f"{label}: {ing} appears twice; the second line was left out")
                continue
            seen.add(norm(ing))
            quantity = 1 if qty is None else qty
            quantity_g = round(per_unit * quantity, 2)
            if quantity_g <= 0:
                report["left_out_lines"].append(f"{label}: {ing}: quantity {qty} gives no grams")
                continue
            if unit in adjustable:
                note = adjust_note
            else:
                said = f"{qty:g} {unit}" if qty is not None else unit
                note = f"Original: {said} (estimated grams)"
            if alternatives:
                note += " Or: " + ", ".join(alternatives) + "."
            if item.get("preparation"):
                note += " Prep: " + item["preparation"] + "."
            key = slug(ing)
            if key not in ingredients:
                ingredients[key] = {
                    "key": key,
                    "name": ing,
                    "purchaseChannel": attr["channel"],
                    "groceryCategory": attr["category"],
                    "dietClass": attr["diet"],
                    "allergens": attr.get("allergens", []),
                }
            lines.append({"ingredientKey": key, "quantityG": quantity_g, "estimated": True, "note": note[:MAX_NOTE]})
            report["estimated"].append(f"{label}: {ing} = {quantity_g} g ({note})")
        kind = meal.get("kind") if meal.get("kind") in KINDS else "MEAL"
        if not lines or (not steps and kind != "SNACK_OPTION"):
            report["skipped_meals"].append(
                f"{label}: {'no usable ingredients' if not lines else 'no steps'}; not imported")
            continue
        notes = " ".join(n.strip() for n in meal.get("preparation_notes", []) if n and n.strip())
        recipes.append({
            "key": slug(name),
            "kind": kind,
            "name": name,
            "description": notes[:2000] or None,
            "cuisine": cuisine,
            "prepMinutes": 0,
            "cookMinutes": 0,
            "difficulty": difficulty,
            "servings": max(1, int(meal.get("servings") or 1)),
            "sourceVideoRef": f"meals-file:{meal.get('meal_id', '')}",
            "ingredients": lines,
            "steps": steps,
        })
        report["defaults"].append(
            f"{label}: cuisine={cuisine}, difficulty={difficulty}, prep and cook minutes=0"
            + ("" if meal.get("servings") else ", servings=1 (not in the file)") + "; please correct in review")

    used = {l["ingredientKey"] for r in recipes for l in r["ingredients"]} - existing
    report["reused"] = sorted(k for k in existing if any(
        l["ingredientKey"] == k for r in recipes for l in r["ingredients"]))
    catalogue = {
        "formatVersion": 1,
        "sources": [],
        "ingredients": [v for k, v in ingredients.items() if k in used],
        "recipes": recipes,
    }
    return catalogue, report


def write_report(report, catalogue):
    out = ["# Conversion report", "",
           f"{len(catalogue['recipes'])} recipes and {len(catalogue['ingredients'])} ingredients written.",
           "Ingredients have no nutrition values yet; they show as not available until sourced values are added.", ""]
    titles = {
        "skipped_meals": "Meals not imported",
        "left_out_lines": "Ingredient lines left out",
        "duplicates": "Duplicate lines",
        "defaults": "Fields filled with defaults (correct in review)",
        "reused": "Ingredients already in the catalogue, used as they are (not in the file)",
        "estimated": "Estimated gram values (all of them)",
    }
    for key, title in titles.items():
        out.append(f"## {title} ({len(report[key])})")
        out.extend(f"- {line}" for line in report[key]) if report[key] else out.append("- none")
        out.append("")
    return "\n".join(out)


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("input")
    parser.add_argument("output_dir")
    parser.add_argument("--cuisine", default="Indian")
    parser.add_argument("--existing", default="", help="comma-separated keys already in the catalogue, left out of the file")
    parser.add_argument("--difficulty", default="EASY", choices=["EASY", "MEDIUM", "HARD"])
    args = parser.parse_args()
    catalogue, report = convert(json.loads(Path(args.input).read_text()), args.cuisine, args.difficulty,
                                  existing=[k for k in args.existing.split(",") if k])
    out = Path(args.output_dir)
    out.mkdir(parents=True, exist_ok=True)
    (out / "catalogue.json").write_text(json.dumps(catalogue, indent=2, ensure_ascii=False) + "\n")
    (out / "report.md").write_text(write_report(report, catalogue))
    print(f"{len(catalogue['recipes'])} recipes, {len(catalogue['ingredients'])} ingredients -> {out}")


if __name__ == "__main__":
    main()
