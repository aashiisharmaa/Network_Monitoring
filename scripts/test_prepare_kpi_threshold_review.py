import tempfile
import unittest
from pathlib import Path
from openpyxl import load_workbook
from prepare_kpi_threshold_review import create_review


class ReviewTest(unittest.TestCase):
    def test_counts_and_never_marks_customer_approval(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            source = root / 'source.csv'
            source.write_text('cell,=metric\nA,2\nB,\nC,invalid\nD,nan\n', encoding='utf-8')
            output = root / 'review.xlsx'
            self.assertEqual(2, create_review([source], output))
            book = load_workbook(output, data_only=False)
            rows = list(book['Source review'].values)
            self.assertEqual("'=metric", rows[2][1])
            self.assertEqual((4, 1, 1, 2), rows[2][2:6])
            self.assertEqual('UNAPPROVED', rows[2][11])
            self.assertIsNone(rows[2][9])
            book.close()
            with self.assertRaises(FileExistsError):
                create_review([source], output)

    def test_rejects_malformed_source(self):
        with tempfile.TemporaryDirectory() as temp:
            root = Path(temp)
            source = root / 'source.csv'
            source.write_text('a,b\n1\n', encoding='utf-8')
            with self.assertRaisesRegex(ValueError, 'malformed'):
                create_review([source], root / 'review.xlsx')


if __name__ == '__main__':
    unittest.main()
