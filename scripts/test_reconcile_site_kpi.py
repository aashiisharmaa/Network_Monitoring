import csv
import json
import tempfile
import unittest
from pathlib import Path
from reconcile_site_kpi import reconcile


class ReconciliationTest(unittest.TestCase):
    def test_exact_matching_and_unresolved_rows_do_not_guess_band(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            sites = root / 'sites.csv'
            kpi = root / 'kpi.csv'
            sites.write_text('4G Site Name,4G Cell Name\nSITE_A,SITE_A_L18_A\n', encoding='utf-8')
            kpi.write_text('Site,cell_name\nSITE_A,site_a_l18_a\nSITE_A,SITE_A_L21_A\nSITE_A,=BAD\n', encoding='utf-8')
            out = root / 'out'
            result = reconcile(sites, [kpi], out)
            self.assertEqual((1, 2), (result['files'][0]['matched_cells'], result['files'][0]['unmatched_cells']))
            with (out / 'unmatched-cells.csv').open(encoding='utf-8-sig', newline='') as stream:
                rows = list(csv.DictReader(stream))
            unresolved = next(row for row in rows if row['unmatched_cell'] == 'SITE_A_L21_A')
            self.assertEqual('SITE_A_L18_A', unresolved['inventory_cells_at_same_site'])
            self.assertIn('UNRESOLVED', unresolved['decision'])
            self.assertTrue(any(row['unmatched_cell'] == "'=BAD" for row in rows))
            self.assertEqual(64, len(json.loads((out / 'summary.json').read_text())['site_sha256']))

    def test_duplicates_conflicts_and_missing_site_need_review(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            sites, kpi = root / 'sites.csv', root / 'kpi.csv'
            sites.write_text('4G Site Name,4G Cell Name\nA,C1\nA,C2\nB,C2\nA,C3\nA,C4\n', encoding='utf-8')
            kpi.write_text('Site,cell_name\nA,C1\nA,C2\nB,C3\n,C4\n', encoding='utf-8')
            out = root / 'out'
            result = reconcile(sites, [kpi], out)
            self.assertEqual(1, result['files'][0]['matched_cells'])
            self.assertEqual({'DUPLICATE_INVENTORY_CELL': 1, 'SITE_CONFLICT': 1, 'SITE_NOT_PROVIDED': 1}, result['files'][0]['unresolved_by_reason'])
            with self.assertRaises(FileExistsError):
                reconcile(sites, [kpi], out)


if __name__ == '__main__':
    unittest.main()
