"""Prepare a read-only KPI source profile for customer threshold review."""
import argparse
import csv
import hashlib
import math
from pathlib import Path
from openpyxl import Workbook
from openpyxl.styles import Font, PatternFill, Alignment


def safe_text(value):
    value = str(value)
    return "'" + value if value.lstrip().startswith(('=', '+', '-', '@')) else value


def profile(path):
    digest = hashlib.sha256()
    with path.open('rb') as source:
        for block in iter(lambda: source.read(1024 * 1024), b''):
            digest.update(block)
    checksum = digest.hexdigest()
    with path.open(encoding='utf-8-sig', newline='') as stream:
        reader = csv.reader(stream)
        headers = next(reader, [])
        if not headers or any(not name.strip() for name in headers) or len(set(headers)) != len(headers):
            raise ValueError(f'{path.name}: empty or duplicate headers are not supported')
        counts = [[0, 0, 0] for _ in headers]
        total = 0
        for row in reader:
            if len(row) != len(headers):
                raise ValueError(f'{path.name}: malformed row {total + 2}')
            total += 1
            for index, raw in enumerate(row):
                if not raw.strip():
                    counts[index][0] += 1
                    continue
                try:
                    number = float(raw)
                    if not math.isfinite(number):
                        raise ValueError('non-finite')
                    counts[index][1] += 1
                except ValueError:
                    counts[index][2] += 1
    return checksum, total, list(zip(headers, counts))


def create_review(paths, output):
    if output.exists():
        raise FileExistsError('Review workbook already exists; choose a new name.')
    profiles = [(path, *profile(path)) for path in paths]
    book = Workbook()
    intro = book.active
    intro.title = 'Instructions'
    for row in [
        ['KPI and threshold review — UNAPPROVED'],
        ['Source coverage is descriptive. Numeric values may include identifiers; no metric, unit, direction or threshold is inferred.'],
        ['For each applicable metric, the customer should review the mapping, unit, comparison, target and business interpretation.'],
        ['Blank and non-numeric counts do not certify data quality. Prepared files may differ from the active portal dataset.'],
        ['This workbook does not modify portal settings. Approval and effective date must be recorded by the responsible customer.'],
    ]:
        intro.append(row)
    intro.column_dimensions['A'].width = 115
    intro['A1'].font = Font(bold=True, size=16, color='17365D')
    for row in intro.iter_rows(min_row=2):
        row[0].alignment = Alignment(wrap_text=True, vertical='top')
        intro.row_dimensions[row[0].row].height = 30
    sheet = book.create_sheet('Source review')
    columns = ['Source file', 'Source column', 'Source rows', 'Blank rows', 'Numeric finite rows', 'Other nonblank rows', 'Reviewed metric mapping', 'Reviewed unit', 'Comparison operator', 'Customer target', 'Interpretation', 'Review status', 'Reviewer', 'Approval date', 'Notes']
    sheet.append(columns)
    for path, _, total, values in profiles:
        for name, (blank, numeric, other) in values:
            sheet.append([safe_text(path.name), safe_text(name), total, blank, numeric, other, '', '', '', '', '', 'UNAPPROVED', '', '', ''])
    sheet.freeze_panes = 'C2'
    sheet.auto_filter.ref = sheet.dimensions
    for cell in sheet[1]:
        cell.fill = PatternFill('solid', fgColor='17365D')
        cell.font = Font(bold=True, color='FFFFFF')
        cell.alignment = Alignment(wrap_text=True)
    sheet.row_dimensions[1].height = 32
    for column in 'ABCDEFGHIJKLMNO':
        sheet.column_dimensions[column].width = 36 if column in {'B', 'K', 'O'} else 23
    sources = book.create_sheet('Source hashes')
    sources.append(['Prepared source file', 'SHA-256', 'Rows'])
    for path, checksum, total, _ in profiles:
        sources.append([safe_text(path.name), checksum, total])
    sources.column_dimensions['A'].width = 40
    sources.column_dimensions['B'].width = 68
    sources.column_dimensions['C'].width = 16
    output.parent.mkdir(parents=True, exist_ok=True)
    # Exclusive creation prevents replacing an existing review.
    with output.open('xb') as target:
        book.save(target)
    book.close()
    return sum(len(values) for _, _, _, values in profiles)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--sources', type=Path, nargs='+', required=True)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    print(f'Prepared {create_review(args.sources, args.output)} unapproved source-column review rows; portal settings unchanged.')


if __name__ == '__main__':
    main()
