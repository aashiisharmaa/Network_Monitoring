"""Profile the three Excel examples embedded in an alarm BRD without importing data."""
import argparse
import hashlib
import io
import json
from collections import Counter
from pathlib import Path
from zipfile import ZipFile

from openpyxl import load_workbook


def profile(document):
    result = {"document_sha256": hashlib.sha256(document).hexdigest(), "workbooks": []}
    with ZipFile(io.BytesIO(document)) as archive:
        names = sorted(name for name in archive.namelist()
                       if name.startswith("word/embeddings/") and name.endswith(".xlsx"))
        for name in names:
            content = archive.read(name)
            book = load_workbook(io.BytesIO(content), read_only=False, data_only=False, keep_links=False)
            cached = load_workbook(io.BytesIO(content), read_only=False, data_only=True, keep_links=False)
            workbook = {"name": Path(name).name, "sha256": hashlib.sha256(content).hexdigest(), "sheets": []}
            for sheet in book:
                values = cached[sheet.title]
                formulas = errors = negative_ages = nonempty_rows = 0
                header = {}
                severity = Counter()
                for row in sheet.iter_rows():
                    if any(cell.value is not None for cell in row):
                        nonempty_rows += 1
                    if row[0].row == 1:
                        header = {str(cell.value).strip().lower(): cell.column for cell in row if cell.value is not None}
                    for cell in row:
                        if cell.data_type == "f":
                            formulas += 1
                        v = values.cell(cell.row, cell.column)
                        if v.data_type == "e":
                            errors += 1
                    severity_col = header.get("severity")
                    if severity_col and row[0].row > 1:
                        v = values.cell(row[0].row, severity_col).value
                        if v is not None:
                            severity[str(v).strip().upper()] += 1
                    age_col = header.get("ageingformula")
                    if age_col and row[0].row > 1:
                        v = values.cell(row[0].row, age_col).value
                        if isinstance(v, (int, float)) and v < 0:
                            negative_ages += 1
                workbook["sheets"].append({"name": sheet.title, "visibility": sheet.sheet_state,
                    "nonempty_rows": nonempty_rows, "formula_cells": formulas,
                    "cached_errors": errors, "negative_cached_age_values": negative_ages,
                    "source_severity_counts": dict(severity)})
            book.close()
            cached.close()
            result["workbooks"].append(workbook)
    return result


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("document", type=Path)
    parser.add_argument("--output", type=Path, required=True)
    args = parser.parse_args()
    result = profile(args.document.read_bytes())
    args.output.parent.mkdir(parents=True, exist_ok=True)
    args.output.write_text(json.dumps(result, indent=2) + "\n", encoding="utf-8")
    print(f"Profiled {len(result['workbooks'])} embedded workbooks; wrote {args.output}")


if __name__ == "__main__":
    main()
