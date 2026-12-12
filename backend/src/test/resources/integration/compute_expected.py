"""Calcule les JSON attendus par MarginDebtIntegrationTest, sans utiliser le code Java. Non exécuté par Maven.

    python compute_expected.py         (après generate_fixtures.py, bibliothèque standard seule)

Lit les mêmes fixtures que le test et applique la méthode Current Market Valuation avec le module statistics.
"""
import json
import math
import re
import statistics
import zipfile
from decimal import ROUND_HALF_UP, Decimal
from pathlib import Path

HERE = Path(__file__).resolve().parent
THRESHOLD = 0.65


def shift(month, offset):
    year, number = map(int, month.split("-"))
    n = year * 12 + number - 1 + offset
    return f"{n // 12}-{n % 12 + 1:02d}"


def rounded(value, digits):
    return float(Decimal(repr(value)).quantize(Decimal(1).scaleb(-digits), ROUND_HALF_UP)) + 0.0


def read_debt():
    sheet = zipfile.ZipFile(HERE / "finra-margin-statistics.xlsx").read("xl/worksheets/sheet1.xml").decode()
    rows = re.findall(r"<t>(\d{4}-\d{2})</t></is></c><c r=\"B\d+\"><v>(\d+)</v>", sheet)
    return {month: int(millions) / 1000 for month, millions in rows}


def read_fred(name):
    observations = json.loads((HERE / name).read_text(encoding="utf-8"))["observations"]
    return {o["date"][:7]: float(o["value"]) for o in observations if o["value"] != "."}


def status(z):
    for bound, name, label in ((2, "TRES_OPTIMISTE", "Très optimiste"), (1, "OPTIMISTE", "Optimiste")):
        if z >= bound:
            return name, label
    for bound, name, label in ((-1, "NEUTRE", "Neutre"), (-2, "PESSIMISTE", "Pessimiste")):
        if z > bound:
            return name, label
    return "TRES_PESSIMISTE", "Très pessimiste"


def series(mode):
    debt, market, cpi = read_debt(), read_fred("fred-sp500.json"), read_fred("fred-cpiaucsl.json")
    estimated = {m for m in debt if m not in cpi and shift(m, -1) in cpi and shift(m, 1) in cpi}
    cpi |= {m: math.sqrt(cpi[shift(m, -1)] * cpi[shift(m, 1)]) for m in estimated}

    ratios = {}
    for month in sorted(debt):
        year_ago = shift(month, -12)
        if year_ago in debt:
            inflation = cpi[month] / cpi[year_ago] if mode == "real" else 1
            ratios[month] = (debt[month] - debt[year_ago] * inflation) / market[month]
    mean, deviation = statistics.mean(ratios.values()), statistics.stdev(ratios.values())

    points = []
    for month, ratio in ratios.items():
        z = (ratio - mean) / deviation
        name, label = status(z)
        points.append({
            "month": month,
            "debtBillions": rounded(debt[month], 1),
            "marketIndex": rounded(market[month], 2),
            "cpi": rounded(cpi[month], 3),
            "cpiEstimated": mode == "real" and bool({month, shift(month, -12)} & estimated),
            "ratioPct": rounded(ratio * 100, 2),
            "zScore": rounded(z, 2),
            "status": name,
            "statusLabel": label,
            "dcaPaused": z > THRESHOLD,
        })
    return {
        "mode": mode,
        "threshold": THRESHOLD,
        "statistics": {"mean": rounded(mean, 4), "stdDev": rounded(deviation, 4), "count": len(points)},
        "points": points,
        "sources": {
            "debt": "FINRA",
            "market": "S&P 500 (Shiller avant 2016-12, FRED ensuite)",
            "cpi": "FRED CPIAUCSL",
        },
        "collectedAt": "ignoré par la comparaison, vérifié à part",
    }


def write(name, content):
    (HERE / name).write_text(json.dumps(content, ensure_ascii=False, indent=2) + "\n", encoding="utf-8", newline="\n")


if __name__ == "__main__":
    real = series("real")
    write("expected-series-real.json", real)
    write("expected-series-nominal.json", series("nominal"))
    last = real["points"][-1]
    write("expected-latest-real.json", {
        **{key: last[key] for key in ("month", "zScore", "status", "statusLabel", "dcaPaused")},
        "threshold": THRESHOLD, "mode": "real", "cpiEstimated": last["cpiEstimated"],
    })
