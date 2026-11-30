"""Extract source-observed alarm examples for review, without creating customer rules."""
import argparse
import csv
import hashlib
import json
from collections import Counter
from pathlib import Path
from openpyxl import load_workbook


def text(value):
    if value is None:
        return ''
    if isinstance(value, float) and value.is_integer():
        return str(int(value))
    return str(value).strip()


def safe_csv(value):
    return "'" + value if value.lstrip().startswith(('=', '+', '-', '@')) else value


def draft(workbook_path, sheet_name, output):
    with workbook_path.open('rb') as stream:
        checksum = hashlib.file_digest(stream, 'sha256').hexdigest()
    workbook = load_workbook(workbook_path, read_only=True, data_only=False, keep_links=False)
    try:
        if sheet_name not in workbook.sheetnames:
            raise ValueError('The selected sheet was not found.')
        sheet = workbook[sheet_name]
        rows = sheet.iter_rows()
        header = next(rows, None)
        if header is None:
            raise ValueError('The selected sheet is empty.')
        names = [text(cell.value) for cell in header]
        required = ['OEM', 'Alarm Number', 'Alarm Text', 'Severity']
        if any(names.count(name) != 1 for name in required):
            raise ValueError('The selected sheet must have exactly one OEM, Alarm Number, Alarm Text and Severity header.')
        indices = [names.index(name) for name in required]
        groups = {}
        skipped_blank = 0
        for row_number, row in enumerate(rows, start=2):
            selected = [row[index] if index < len(row) else None for index in indices]
            if any(cell is not None and cell.data_type == 'f' for cell in selected):
                raise ValueError('Formula found in a source alarm field; supply source values instead.')
            oem, code, alarm, severity = [text(cell.value if cell is not None else None) for cell in selected]
            if not any((oem, code, alarm, severity)):
                skipped_blank += 1
                continue
            key = (oem.casefold(), code.casefold(), alarm.casefold())
            item = groups.setdefault(key, {'oem': oem, 'alarm_code': code, 'alarm_text': alarm,
                                           'severities': Counter(), 'rows': 0, 'source_row_numbers': [], 'missing_severity_rows': 0})
            item['rows'] += 1
            item['source_row_numbers'].append(str(row_number))
            if severity:
                item['severities'][severity.upper()] += 1
            else:
                item['missing_severity_rows'] += 1
        code_texts = {}
        for item in groups.values():
            if item['oem'] and item['alarm_code']:
                code_texts.setdefault((item['oem'].casefold(), item['alarm_code'].casefold()), set()).add(item['alarm_text'].casefold())
        records = []
        for _, item in sorted(groups.items()):
            severities = sorted(item['severities'])
            records.append({'oem': item['oem'], 'alarm_code': item['alarm_code'], 'alarm_text': item['alarm_text'],
                            'source_rows': item['rows'], 'source_row_numbers': ' | '.join(item['source_row_numbers']),
                            'observed_source_severities': ' | '.join(severities),
                            'missing_source_severity_rows': item['missing_severity_rows'],
                            'conflicting_source_severities': 'YES' if len(severities) > 1 else 'NO',
                            'code_has_multiple_texts': 'YES' if item['oem'] and item['alarm_code'] and len(code_texts[(item['oem'].casefold(), item['alarm_code'].casefold())]) > 1 else 'NO',
                            'customer_severity': '', 'include_in_dashboard': '', 'service_affecting': '',
                            'site_down': '', 'review_status': 'UNAPPROVED - REVIEW REQUIRED'})
        output.mkdir(parents=True, exist_ok=True)
        target = output / 'alarm-catalogue-review.csv'
        if target.exists() or (output / 'summary.json').exists():
            raise FileExistsError('Review output already exists; choose a new output directory.')
        fields = ['oem', 'alarm_code', 'alarm_text', 'source_rows', 'source_row_numbers', 'observed_source_severities',
                  'missing_source_severity_rows', 'conflicting_source_severities', 'code_has_multiple_texts', 'customer_severity',
                  'include_in_dashboard', 'service_affecting', 'site_down', 'review_status']
        with target.open('x', encoding='utf-8-sig', newline='') as stream:
            writer = csv.DictWriter(stream, fieldnames=fields)
            writer.writeheader()
            writer.writerows({key: safe_csv(value) if isinstance(value, str) else value
                              for key, value in row.items()} for row in records)
        summary = {'workbook_sha256': checksum, 'source_sheet': sheet_name, 'groups': len(records),
                   'source_rows': sum(item['source_rows'] for item in records),
                   'missing_alarm_text_groups': sum(not item['alarm_text'] for item in records),
                   'missing_oem_groups': sum(not item['oem'] for item in records),
                   'missing_alarm_code_groups': sum(not item['alarm_code'] for item in records),
                   'conflicting_severity_groups': sum(item['conflicting_source_severities'] == 'YES' for item in records),
                   'multiple_text_code_groups': sum(item['code_has_multiple_texts'] == 'YES' for item in records),
                   'blank_rows_skipped': skipped_blank, 'status': 'UNAPPROVED - source examples only'}
        with (output / 'summary.json').open('x', encoding='utf-8') as stream:
            stream.write(json.dumps(summary, indent=2) + '\n')
        return summary
    finally:
        workbook.close()


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--workbook', type=Path, required=True)
    parser.add_argument('--sheet', default='Unique_Alarm')
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    result = draft(args.workbook, args.sheet, args.output)
    print(f"Prepared {result['groups']} unapproved groups from {result['source_rows']} source rows; no portal configuration was changed.")


if __name__ == '__main__':
    main()
