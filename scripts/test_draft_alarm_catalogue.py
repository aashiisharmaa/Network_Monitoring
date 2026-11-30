import csv
import tempfile
import unittest
from pathlib import Path
from openpyxl import Workbook
from draft_alarm_catalogue import draft


class AlarmCatalogueDraftTest(unittest.TestCase):
    def test_source_severity_conflicts_do_not_create_customer_rules(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            path = root / 'source.xlsx'
            book = Workbook()
            sheet = book.active
            sheet.title = 'Unique_Alarm'
            sheet.append(['OEM', 'Alarm Number', 'Alarm Text', 'Severity'])
            sheet.append(['Nokia', 42, 'Sample Alarm', 'Major'])
            sheet.append(['nokia', 42, 'sample alarm', 'Critical'])
            sheet.append(['Nokia', 43, None, None])
            sheet.append(['Nokia', 44, '=not a formula', 'Minor'])
            sheet.cell(5, 3).data_type = 's'
            sheet.append(['Nokia', 42, 'Different alarm', 'Major'])
            book.save(path)
            result = draft(path, 'Unique_Alarm', root / 'out')
            self.assertEqual(5, result['source_rows'])
            self.assertEqual(1, result['conflicting_severity_groups'])
            self.assertEqual(1, result['missing_alarm_text_groups'])
            with (root / 'out/alarm-catalogue-review.csv').open(encoding='utf-8-sig', newline='') as stream:
                rows = list(csv.DictReader(stream))
            conflict = next(row for row in rows if row['alarm_code'] == '42' and row['alarm_text'] == 'Sample Alarm')
            self.assertEqual('YES', conflict['conflicting_source_severities'])
            self.assertEqual('YES', conflict['code_has_multiple_texts'])
            self.assertEqual('2 | 3', conflict['source_row_numbers'])
            self.assertEqual('', conflict['customer_severity'])
            self.assertEqual('', conflict['include_in_dashboard'])
            self.assertTrue(all('UNAPPROVED' in row['review_status'] for row in rows))
            self.assertTrue(any(row['alarm_text'].startswith("'=not") for row in rows))
            with self.assertRaises(FileExistsError):
                draft(path, 'Unique_Alarm', root / 'out')

    def test_rejects_formula_in_alarm_field(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            path = root / 'source.xlsx'
            book = Workbook()
            sheet = book.active
            sheet.title = 'Unique_Alarm'
            sheet.append(['OEM', 'Alarm Number', 'Alarm Text', 'Severity'])
            sheet.append(['Nokia', 1, '=1+1', 'Major'])
            book.save(path)
            with self.assertRaisesRegex(ValueError, 'Formula'):
                draft(path, 'Unique_Alarm', root / 'out')


if __name__ == '__main__':
    unittest.main()
