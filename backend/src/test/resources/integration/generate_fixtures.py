"""Génère les fixtures SYNTHÉTIQUES de la dette sur marge. Non exécuté par Maven.

    python generate_fixtures.py        (depuis n'importe quel dossier, bibliothèque standard seule)

Les xlsx reprennent la structure du vrai fichier FINRA : une feuille « Customer Margin Balances »,
quatre colonnes, mois AAAA-MM en texte, montants en millions de dollars, mois le plus récent en premier.
"""
import json
import math
import zipfile
from pathlib import Path
from xml.sax.saxutils import escape

HERE = Path(__file__).resolve().parent
UNIT = HERE.parent / "margindebt"
HEADER = [
    "Year-Month",
    "Debit Balances in Customers' Securities Margin Accounts",
    "Free Credit Balances in Customers' Cash Accounts",
    "Free Credit Balances in Customers' Securities Margin Accounts",
]
MISSING_CPI = "2025-10"


def months(year, month, count):
    start = year * 12 + month - 1
    return [f"{n // 12}-{n % 12 + 1:02d}" for n in range(start, start + count)]


def write_xlsx(path, rows):
    def cell(column, row, value):
        ref = f"{'ABCD'[column]}{row}"
        if isinstance(value, str):
            return f'<c r="{ref}" t="inlineStr"><is><t>{escape(value)}</t></is></c>'
        return f'<c r="{ref}"><v>{value}</v></c>'

    body = "".join(
        f'<row r="{r}">' + "".join(cell(c, r, v) for c, v in enumerate(row) if v is not None) + "</row>"
        for r, row in enumerate(rows, start=1)
    )
    main = "http://schemas.openxmlformats.org/spreadsheetml/2006/main"
    rel = "http://schemas.openxmlformats.org/officeDocument/2006/relationships"
    package = "http://schemas.openxmlformats.org/package/2006"
    sheet_type = "application/vnd.openxmlformats-officedocument.spreadsheetml"
    declaration = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>'
    parts = {
        "[Content_Types].xml": f'<Types xmlns="{package}/content-types">'
        '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>'
        '<Default Extension="xml" ContentType="application/xml"/>'
        f'<Override PartName="/xl/workbook.xml" ContentType="{sheet_type}.sheet.main+xml"/>'
        f'<Override PartName="/xl/worksheets/sheet1.xml" ContentType="{sheet_type}.worksheet+xml"/></Types>',
        "_rels/.rels": f'<Relationships xmlns="{package}/relationships">'
        f'<Relationship Id="rId1" Type="{rel}/officeDocument" Target="xl/workbook.xml"/></Relationships>',
        "xl/workbook.xml": f'<workbook xmlns="{main}" xmlns:r="{rel}"><sheets>'
        '<sheet name="Customer Margin Balances" sheetId="1" r:id="rId1"/></sheets></workbook>',
        "xl/_rels/workbook.xml.rels": f'<Relationships xmlns="{package}/relationships">'
        f'<Relationship Id="rId1" Type="{rel}/worksheet" Target="worksheets/sheet1.xml"/></Relationships>',
        "xl/worksheets/sheet1.xml": f'<worksheet xmlns="{main}"><sheetData>{body}</sheetData></worksheet>',
    }
    with zipfile.ZipFile(path, "w", zipfile.ZIP_DEFLATED) as archive:
        for name, xml in parts.items():
            archive.writestr(zipfile.ZipInfo(name, (2026, 1, 1, 0, 0, 0)), declaration + xml, zipfile.ZIP_DEFLATED)


def write_text(path, text):
    path.write_text(text, encoding="utf-8", newline="\n")


def write_fred(path, values, extra):
    write_text(path, json.dumps({
        "realtime_start": "2026-05-25", "realtime_end": "2026-05-25",
        "observation_start": "1997-01-01", "observation_end": "9999-12-31",
        "units": "lin", "output_type": 1, "file_type": "json", "order_by": "observation_date", "sort_order": "asc",
        "count": len(values), "offset": 0, "limit": 100000, **extra,
        "observations": [
            {"realtime_start": "2026-05-25", "realtime_end": "2026-05-25", "date": f"{month}-01", "value": value}
            for month, value in values
        ],
    }, indent=1) + "\n")


def integration():
    period = months(2023, 1, 40)
    debt = [round(600_000 + 9_000 * i + 70_000 * math.sin(i / 4) + 15_000 * math.cos(i * 1.7)) for i in range(40)]
    index = [f"{4000 + 75 * i + 180 * math.sin(i / 3):.2f}" for i in range(40)]
    cpi = [f"{300 * 1.0024 ** i + 0.3 * math.sin(i):.3f}" for i in range(40)]

    write_xlsx(HERE / "finra-margin-statistics.xlsx", [HEADER] + [
        [month, debt[i], 200_000 + 100 * i, 180_000 + 100 * i] for i, month in reversed(list(enumerate(period)))])
    write_fred(HERE / "fred-sp500.json", list(zip(period, index)), {"frequency": "m", "aggregation_method": "eop"})
    # L'API FRED renvoie « . » pour un mois non publié, comme octobre 2025.
    write_fred(HERE / "fred-cpiaucsl.json",
               [(m, "." if m == MISSING_CPI else v) for m, v in zip(period, cpi)], {})
    write_text(HERE / "shiller-sp500.csv",
               "Date,SP500,Dividend,Earnings,Consumer Price Index,Long Interest Rate,Real Price,Real Dividend,Real Earnings,PE10\n"
               "2016-09-01,2150.00,45.0,89.0,241.0,1.6,3000.0,63.0,125.0,26.0\n"
               "2016-10-01,2140.00,45.2,90.0,241.5,1.7,2990.0,63.2,126.0,26.1\n"
               "2016-11-01,2160.00,45.4,92.0,241.3,2.1,3030.0,63.6,129.0,26.5\n")


def unit():
    """En-tête en 4e ligne avec apostrophe typographique, ligne vide et note de bas de page."""
    header = [title.replace("'", "’") for title in HEADER]
    write_xlsx(UNIT / "finra-sample.xlsx", [
        ["Customer Margin Balances (données synthétiques)"], [], ["($ millions)"], header,
        ["2025-03", 880_316, 151_000, 170_000], ["2025-02", 918_144, 150_000, 171_000], [],
        ["2025-01", 937_253, 149_000, 172_000], ["2024-12", None, 148_000, 173_000],
        ["Note : montants en millions de dollars", 1]])
    write_xlsx(UNIT / "finra-without-debt-column.xlsx", [["Year-Month", "Autre colonne"], ["2025-03", 1]])


if __name__ == "__main__":
    UNIT.mkdir(exist_ok=True)
    integration()
    unit()
