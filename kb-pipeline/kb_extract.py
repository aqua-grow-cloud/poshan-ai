#!/usr/bin/env python3
"""Turns transcripts of recorded diet instructions into "meals" files that convert_meals.py can read.

Usage:
  python3 kb_extract.py merge OUT_DIR
  python3 kb_extract.py inventory SOURCE_DIR OUT_DIR
  python3 kb_extract.py extract SOURCE_DIR OUT_DIR [--only ID,ID] [--model qwen3:8b]

SOURCE_DIR holds the *.en.txt transcripts (English translations of audio, with "[unclear]" markers). Nothing is sent
anywhere but a local Ollama server. The model only reads; it never supplies nutrition. Everything it says is checked
against the transcript: an ingredient whose quote is not in the text is flagged, and a quantity that does not appear in
its quote is dropped to "not stated". The recipes still go through a human review before the import.
"""
import argparse
import hashlib
import json
import re
import sys
import urllib.request
from pathlib import Path

DEFAULT_MODEL = "qwen3:8b"
OLLAMA = "http://localhost:11434"
MIN_BODY_CHARS = 120
UNCLEAR = re.compile(r"unclear|garbled|cut off|unintelligible|omitted", re.IGNORECASE)
WORD_VALUES = {
    "a": 1, "an": 1, "one": 1, "single": 1, "two": 2, "couple": 2, "three": 3, "four": 4, "five": 5, "six": 6,
    "seven": 7, "eight": 8, "nine": 9, "ten": 10, "half": 0.5, "quarter": 0.25,
}
# Words that say "some" without a number; any quantity next to them is the model's own reading.
VAGUE_WORDS = {"few", "handful", "handfuls", "pinch", "pinches", "little", "some"}

SCHEMA = {
    "type": "object",
    "properties": {
        "meals": {
            "type": "array",
            "items": {
                "type": "object",
                "properties": {
                    "name": {"type": "string"},
                    "kind": {"type": "string", "enum": ["meal", "drink", "snack_option", "side_dish"]},
                    "time_hint": {"type": ["string", "null"]},
                    "ingredients": {
                        "type": "array",
                        "items": {
                            "type": "object",
                            "properties": {
                                "name": {"type": "string"},
                                "quantity": {"type": ["number", "null"]},
                                "unit": {"type": "string"},
                                "preparation": {"type": ["string", "null"]},
                                "quote": {"type": "string"},
                            },
                            "required": ["name", "quantity", "unit", "preparation", "quote"],
                        },
                    },
                    "preparation_steps": {"type": "array", "items": {"type": "string"}},
                    "notes": {"type": "array", "items": {"type": "string"}},
                },
                "required": ["name", "kind", "time_hint", "ingredients", "preparation_steps", "notes"],
            },
        },
        "guidance": {"type": "array", "items": {"type": "string"}},
    },
    "required": ["meals", "guidance"],
}

SYSTEM = (
    "You read a rough English translation of a spoken diet instruction and list the dishes and drinks in it. "
    "Use only what the text says. Never invent an ingredient, a quantity or a step. "
    "If a quantity is not stated, give null and put the words used in unit (for example 'as required', 'a little', "
    "'to taste', 'a handful'). Use short units: tsp, tbsp, cup, glass, handful, piece, pieces, pinch, inch, spoons, "
    "slice, litre. For every ingredient, copy the exact words from the text that mention it into quote. "
    "Give each dish or drink a name that says what the food is, for example 'Vegetable rice with egg curry'; never "
    "'Meal 1' and never a time. A dish needs at least one ingredient and a name from the text. Sides that are only "
    "named, with no ingredients of their own (a salad, 'with chutney'), are not dishes. "
    "An ingredient is a single food: 'tea or green tea' is one ingredient, 'Tea'; never a dish and never a choice. "
    "Give the amount as a number in quantity and the measure in unit: 'four almonds' is quantity 4, unit pieces; "
    "'a teaspoon of peanuts' is quantity 1, unit tsp; 'about one cup of onion' is quantity 1, unit cup. "
    "kind is meal for a cooked dish eaten as a meal, drink for an infusion, juice or tea, side_dish for something "
    "served with a meal, and snack_option for a food or simple mix to eat when hungry. When the text lists foods to "
    "eat if still hungry, give each food or simple combination as its own snack_option, with the food as its "
    "ingredient. Put any instruction that is not about a food or drink into guidance, not into meals; if there "
    "is none, give an empty guidance list. Answer only with JSON."
)


def body_of(text):
    """The transcript without its header line."""
    lines = text.strip().splitlines()
    if lines and lines[0].startswith("[English translation"):
        lines = lines[1:]
    return "\n".join(lines).strip()


def squash(text):
    return re.sub(r"\s+", " ", text).strip().lower()


def inventory(source_dir):
    """One entry per transcript: size, how much is unclear, duplicates and whether it is usable at all."""
    entries, seen = [], {}
    for path in sorted(Path(source_dir).glob("*.en.txt")):
        body = body_of(path.read_text())
        digest = hashlib.sha256(squash(body).encode()).hexdigest()
        unclear = len(UNCLEAR.findall(body))
        entry = {
            "id": path.name.removesuffix(".en.txt"),
            "chars": len(body),
            "unclear_markers": unclear,
            "unclear_per_1000_chars": round(unclear * 1000 / max(len(body), 1), 1),
            "status": "usable",
            "duplicate_of": None,
        }
        if len(body) < MIN_BODY_CHARS or "unintelligible" in body.lower()[:200]:
            entry["status"] = "unusable"
        elif digest in seen:
            entry["status"] = "duplicate"
            entry["duplicate_of"] = seen[digest]
        else:
            seen[digest] = entry["id"]
        entries.append(entry)
    return entries


def ollama_chat(model, system, user, schema):
    body = json.dumps({
        "model": model, "stream": False, "think": False, "keep_alive": "10m",
        "options": {"temperature": 0, "num_ctx": 8192},
        "messages": [{"role": "system", "content": system}, {"role": "user", "content": user}],
        "format": schema,
    }).encode()
    request = urllib.request.Request(f"{OLLAMA}/api/chat", body, {"Content-Type": "application/json"})
    with urllib.request.urlopen(request, timeout=600) as response:
        return json.loads(json.loads(response.read())["message"]["content"])


def _quantity_in(quote, quantity):
    """A stated number must be in its quote: as digits, or as a number word with the same value."""
    tokens = re.findall(r"[a-z]+|\d+(?:\.\d+)?", quote.lower())
    for token in tokens:
        if token in VAGUE_WORDS:
            return True
        value = WORD_VALUES.get(token)
        if value is None and token[0].isdigit():
            value = float(token)
        if value is not None and abs(value - float(quantity)) < 1e-9:
            return True
    return False


UNIT_WORDS = {
    "teaspoon": "tsp", "teaspoons": "tsp", "tsp": "tsp", "tablespoon": "tbsp", "tablespoons": "tbsp", "tbsp": "tbsp",
    "cup": "cup", "cups": "cup", "glass": "glass", "glasses": "glass", "spoon": "spoons", "spoons": "spoons",
    "slice": "slice", "slices": "slice", "inch": "inch", "piece": "piece", "pieces": "pieces", "litre": "litre",
    "litres": "litre", "handful": "handful", "handfuls": "handful", "pinch": "pinch", "pinches": "pinch",
    "bowl": "bowl", "clove": "pieces", "cloves": "pieces",
}
GENERIC_NAME = re.compile(r"^(meal \d+|guidance|additional options|water|salad|.*\bor\b.*)$", re.IGNORECASE)


def split_amount(item):
    """Moves an amount the model left inside the unit ("four", "a teaspoon", "about one cup") into quantity and unit."""
    if item.get("quantity") is not None:
        return item
    words = re.findall(r"[a-z]+|\d+(?:\.\d+)?", (item.get("unit") or "").lower())
    words = [w for w in words if w not in {"about", "around", "approximately", "of", "small", "large"}]
    if not words:
        return item
    first = words[0]
    value = WORD_VALUES.get(first) if not first[0].isdigit() else float(first)
    if value is None or first in {"few", "couple"}:
        return item
    rest = words[1:]
    if len(rest) >= 2 and rest[0] in {"or", "to"}:  # "three or four": the middle, like a range
        other = WORD_VALUES.get(rest[1]) if not rest[1][0].isdigit() else float(rest[1])
        if other is None:
            return item
        value, rest = (value + other) / 2, rest[2:]
    unit = UNIT_WORDS.get(rest[0]) if rest else "pieces"
    if unit is None or len(rest) > 1:
        return item
    return {**item, "quantity": value, "unit": unit}


VAGUE_UNITS = ("as required", "as needed", "a little", "to taste", "a few", "some", "plenty")


def ground_unit(item):
    """A measure the quote never mentions is the model's own; with no amount stated it falls back to "as required"."""
    unit = (item.get("unit") or "").strip().lower()
    if item.get("quantity") is not None or not unit or unit.startswith(VAGUE_UNITS):
        return item
    quote_words = set(re.findall(r"[a-z]+", item.get("quote", "").lower()))
    unit_words = set(re.findall(r"[a-z]+", unit)) - {"a", "an", "of", "the"}
    singular = {w.rstrip("s") for w in quote_words}
    if all(w.rstrip("s") in singular for w in unit_words):
        return item
    return {**item, "unit": "as required"}


def verify(extracted, body):
    """Checks the model's answer against the transcript. Returns the cleaned answer and a list of flags."""
    text, flags = squash(body), []
    meals = []
    for meal in extracted.get("meals", []):
        if GENERIC_NAME.match(meal["name"].strip()):
            flags.append(f"{meal['name']}: not a dish name; dropped")
            continue
        ingredients = []
        for item in meal.get("ingredients", []):
            item = split_amount(dict(item))
            quote = squash(item.get("quote", ""))
            item["verified"] = bool(quote) and quote in text
            if not item["verified"]:
                flags.append(f"{meal['name']}: '{item['name']}' quote not found in the transcript")
            if item.get("quantity") is not None and not _quantity_in(quote, item["quantity"]):
                flags.append(
                    f"{meal['name']}: '{item['name']}' quantity {item['quantity']} is not in its quote; set to not stated")
                item["quantity"] = None
                item["unit"] = item["unit"] or "as required"
            if GENERIC_NAME.match(item["name"].strip()):
                flags.append(f"{meal['name']}: '{item['name']}' is not a single food; left out")
                continue
            item = ground_unit(item)
            ingredients.append(item)
        if not ingredients:
            flags.append(f"{meal['name']}: no ingredients; dropped")
            continue
        meals.append({**meal, "ingredients": ingredients})
    return {"meals": meals, "guidance": extracted.get("guidance", [])}, flags


KINDS = {"meal": "MEAL", "drink": "DRINK", "snack_option": "SNACK_OPTION", "side_dish": "SIDE_DISH"}


def to_meals_file(source_id, cleaned, body):
    """The layout convert_meals.py reads, with the extraction details kept alongside."""
    meals = []
    for index, meal in enumerate(cleaned["meals"], start=1):
        meals.append({
            "meal_id": f"{source_id}-{index}",
            "name": meal["name"].strip(),
            "kind": KINDS.get(meal["kind"], "MEAL"),
            "servings": 1,
            "ingredients": [
                {"name": i["name"].strip(), "quantity": i["quantity"], "unit": (i["unit"] or "").strip(),
                 "preparation": i.get("preparation"), "quote": i["quote"], "verified": i["verified"]}
                for i in meal["ingredients"]
            ],
            "preparation_steps": [s for s in meal["preparation_steps"] if s.strip()],
            "preparation_notes": meal["notes"],
            "source": {"id": source_id, "time_hint": meal.get("time_hint")},
        })
    return {"meals": meals, "guidance": cleaned["guidance"], "source_text": body}


def extract_one(source_id, body, chat):
    answer = chat(SYSTEM, "Transcript:\n\n" + body + "\n\nList the dishes and drinks.", SCHEMA)
    cleaned, flags = verify(answer, body)
    return to_meals_file(source_id, cleaned, body), flags


def run_extract(source_dir, out_dir, only, model, chat=None):
    chat = chat or (lambda system, user, schema: ollama_chat(model, system, user, schema))
    out = Path(out_dir)
    (out / "meals").mkdir(parents=True, exist_ok=True)
    entries = inventory(source_dir)
    report = ["# Extraction report", "", f"Model: {model}", ""]
    for entry in entries:
        if only and entry["id"] not in only:
            continue
        if entry["status"] != "usable":
            report.append(f"- {entry['id']}: {entry['status']}"
                          + (f" of {entry['duplicate_of']}" if entry["duplicate_of"] else "") + "; not extracted")
            continue
        body = body_of((Path(source_dir) / f"{entry['id']}.en.txt").read_text())
        try:
            meals_file, flags = extract_one(entry["id"], body, chat)
        except Exception as error:  # a failed file must not stop the others
            report.append(f"- {entry['id']}: extraction failed ({type(error).__name__}: {error})")
            continue
        (out / "meals" / f"{entry['id']}.json").write_text(json.dumps(meals_file, indent=2, ensure_ascii=False) + "\n")
        names = ", ".join(m["name"] for m in meals_file["meals"]) or "no dishes or drinks"
        report.append(f"- {entry['id']}: {len(meals_file['meals'])} meals ({names}); {len(flags)} flags")
        report.extend(f"    - {flag}" for flag in flags)
    (out / "extraction-report.md").write_text("\n".join(report) + "\n")
    return report


def meal_kind(meal):
    """The kind of a meal; earlier extraction files only said dish or drink."""
    return meal.get("kind") or {"drink": "DRINK"}.get(meal.get("category"), "MEAL")


def merge_key(meal):
    return meal_kind(meal), re.sub(r"[^a-z0-9]+", " ", meal["name"].lower()).strip()


def merge_meals(out_dir):
    """Merges dishes with the same name and kind across all extracted files, keeping the one with most ingredients.

    Writes OUT_DIR/merged/meals.json (the layout convert_meals.py reads) and OUT_DIR/merged/merge-report.md."""
    groups = {}
    for path in sorted((Path(out_dir) / "meals").glob("*.json")):
        for meal in json.loads(path.read_text())["meals"]:
            groups.setdefault(merge_key(meal), []).append(meal)
    merged, report = [], ["# Merge report", ""]
    for (kind, name), meals in sorted(groups.items()):
        best = max(meals, key=lambda m: len(m["ingredients"]))
        best = {**best, "kind": kind, "sources": [m["meal_id"] for m in meals]}
        merged.append(best)
        if len(meals) > 1:
            different = {tuple(sorted(i["name"].lower() for i in m["ingredients"])) for m in meals}
            report.append(f"- {kind} '{name}': {len(meals)} copies from {', '.join(m['meal_id'] for m in meals)}; "
                          f"kept {best['meal_id']}" + (f"; {len(different)} different ingredient lists" if len(different) > 1 else ""))
    report.insert(2, f"{sum(len(g) for g in groups.values())} extracted meals became {len(merged)}.")
    target = Path(out_dir) / "merged"
    target.mkdir(exist_ok=True)
    (target / "meals.json").write_text(json.dumps({"meals": merged}, indent=2, ensure_ascii=False) + "\n")
    (target / "merge-report.md").write_text("\n".join(report) + "\n")
    return len(merged), report


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument("command", choices=["inventory", "extract", "merge"])
    parser.add_argument("source_dir", help="the transcripts folder; for merge, the OUT_DIR of extract")
    parser.add_argument("out_dir", nargs="?", default="")
    parser.add_argument("--only", default="", help="comma-separated transcript ids")
    parser.add_argument("--model", default=DEFAULT_MODEL)
    args = parser.parse_args()
    if args.command == "merge":
        count, report = merge_meals(args.source_dir)
        print(f"{count} meals after merging; see {args.source_dir}/merged/merge-report.md")
    elif args.command == "inventory":
        Path(args.out_dir).mkdir(parents=True, exist_ok=True)
        entries = inventory(args.source_dir)
        (Path(args.out_dir) / "inventory.json").write_text(json.dumps(entries, indent=2) + "\n")
        counts = {s: sum(e["status"] == s for e in entries) for s in ("usable", "duplicate", "unusable")}
        print(f"{len(entries)} transcripts: {counts}")
    else:
        only = {x for x in args.only.split(",") if x}
        print("\n".join(run_extract(args.source_dir, args.out_dir, only, args.model)))


if __name__ == "__main__":
    sys.exit(main())
