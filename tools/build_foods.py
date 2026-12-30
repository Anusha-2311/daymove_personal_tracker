"""Rebuild the optional, offline nutrient table from local public data exports."""

import argparse
import csv
import io
from pathlib import Path
from zipfile import ZipFile

import openpyxl


# Everyday portion shortcuts use approximate gram weights. Users can override them.
PORTIONS = {
    "168878": ("White rice, cooked", "cup", 158),
    "169704": ("Brown rice, cooked", "cup", 202),
    "171284": ("Plain yogurt (curd, dahi)", "cup", 245),
    "171265": ("Whole milk", "cup", 244),
    "173424": ("Boiled egg (hard-boiled)", "large egg", 50),
    "173944": ("Banana, raw", "medium banana", 118),
    "171688": ("Apple, raw with skin", "medium apple", 182),
    "171477": ("Chicken breast, roasted", "cup diced", 140),
    "171705": ("Avocado, raw", "cup diced", 150),
    "170567": ("Almonds", "almond", 1.2),
    "173757": ("Boiled chickpeas (chana)", "cup", 164),
    "172475": ("Firm tofu", "cup", 252),
}


def clean(text):
    return " ".join(text.split())


def valid(kcal, protein):
    return kcal is not None and protein is not None and 0 < kcal <= 905 and 0 <= protein <= 100


def recipes(path):
    book = openpyxl.load_workbook(path, read_only=True, data_only=True)
    try:
        rows = book.active.values
        headers = next(rows)
        required = {
            "food_code", "food_name", "energy_kcal", "protein_g", "fat_g",
            "servings_unit", "unit_serving_energy_kcal", "unit_serving_protein_g",
            "unit_serving_fat_g",
        }
        if not required.issubset(headers):
            raise ValueError("Unexpected INDB fields")
        for row in rows:
            data = dict(zip(headers, row))
            code = data["food_code"]
            kcal, protein = data["energy_kcal"], data["protein_g"]
            # Use USDA 173424 for a boiled egg.
            if not valid(kcal, protein) or code == "ASC056":
                continue
            portion_kcal = data["unit_serving_energy_kcal"] or 0
            portion_protein = data["unit_serving_protein_g"]
            # Source review flags for composite dishes, independent of the user's intake.
            if ((data["fat_g"] or 0) > 45 or (data["unit_serving_fat_g"] or 0) > 75
                    or portion_kcal > 1300):
                continue
            unit = clean(data["servings_unit"] or "")
            grams = 100 * portion_kcal / kcal if unit else 0
            # Allow a serving only if its reported protein agrees with the energy ratio.
            if (not 1 <= grams <= 650 or portion_protein is None or len(unit) > 30
                    or abs(grams * protein / 100 - portion_protein) > 0.12):
                grams, unit = 0, ""
            yield (code, clean(data["food_name"]), round(kcal, 5), round(protein, 5),
                   unit, round(grams, 3))
    finally:
        book.close()


def table(archive, name):
    matches = [f for f in archive.namelist() if Path(f).name == name + ".csv"]
    if len(matches) != 1:
        raise ValueError("Missing or ambiguous USDA table " + name)
    with archive.open(matches[0]) as stream:
        yield from csv.DictReader(io.TextIOWrapper(stream, encoding="utf-8-sig"))


def usda(path):
    with ZipFile(path) as archive:
        nutrients = {}
        for row in table(archive, "food_nutrient"):
            nutrient = row["nutrient_id"]
            if nutrient in ("1003", "1008") and row["amount"]:
                nutrients.setdefault(row["fdc_id"], {})[nutrient] = float(row["amount"])
        for row in table(archive, "food"):
            code = row["fdc_id"]
            facts = nutrients.get(code, {})
            kcal, protein = facts.get("1008"), facts.get("1003")
            if not valid(kcal, protein):
                continue
            description = clean(row["description"].replace(
                " (Includes foods for USDA's Food Distribution Program)", ""))
            name, unit, grams = PORTIONS.get(code, (description, "", 0))
            yield code, name, kcal, protein, unit, grams


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("indb", type=Path)
    parser.add_argument("sr_legacy", type=Path)
    parser.add_argument("target", type=Path)
    args = parser.parse_args()
    us = list(usda(args.sr_legacy))
    indian = list(recipes(args.indb))
    rows = [r for r in us if r[0] in PORTIONS] + indian + [r for r in us if r[0] not in PORTIONS]
    if len(rows) != len({r[0] for r in rows}) or not indian or not us:
        raise ValueError("Missing data or duplicate food code")
    strings = []
    for row in rows:
        fields = list(map(str, row))
        if any(ch in field for field in fields for ch in "\t\r\n"):
            raise ValueError("Invalid TSV field in " + row[0])
        strings.append("\t".join(fields) + "\n")
    args.target.write_bytes("".join(strings).encode("utf-8"))
    print(f"{len(indian)} INDB and {len(us)} USDA records written to {args.target}")


if __name__ == "__main__":
    main()
