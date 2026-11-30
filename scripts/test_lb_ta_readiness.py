import sys
import unittest
from pathlib import Path
from unittest.mock import patch

import pandas as pd

sys.path.insert(0, str(Path(__file__).resolve().parents[1] / 'python service'))
import lb_service


def ta_row(cell='A', site='S', band='L18', value=1):
    return {'Cell': cell, 'Site': site, 'Band': band, **{name: value for name in lb_service.DISTANCE_COLUMNS}}


class TimingAdvanceReadinessTest(unittest.TestCase):
    def test_exact_matches_count_kpi_rows_not_just_distinct_cells(self):
        kpi = pd.DataFrame([{'Cell': 'A', 'Site': 'S', 'Band': 'L18'},
                            {'Cell': 'A', 'Site': 'S', 'Band': 'L18'},
                            {'Cell': 'B', 'Site': 'S', 'Band': 'L21'},
                            {'Cell': None, 'Site': 'S', 'Band': 'L18'}])
        ta = pd.DataFrame([ta_row(' A ', 'S', 'L18')])
        self.assertEqual((2, 4), lb_service.ta_match_counts(kpi, ta))

    def test_missing_or_duplicate_identifiers_and_invalid_bins_are_rejected(self):
        kpi = pd.DataFrame([{'Cell': 'A', 'Site': 'S', 'Band': 'L18'}])
        for rows in ([ta_row(), ta_row()], [ta_row(cell='')]):
            with self.assertRaises(ValueError):
                lb_service.ta_match_counts(kpi, pd.DataFrame(rows))
        for value in (-1, 'invalid', None, 0, float('inf')):
            with self.subTest(value=value), self.assertRaises(ValueError):
                lb_service.validate_ta_distances(pd.DataFrame([ta_row(value=value)]))
        lb_service.validate_ta_distances(pd.DataFrame([ta_row()]))

    def test_partial_ta_match_is_visible_and_missing_columns_use_kpi_only(self):
        kpi = pd.DataFrame([{'Cell': 'A', 'Site': 'S', 'Band': 'L18'}, {'Cell': 'B', 'Site': 'S', 'Band': 'L21'}])
        result = pd.DataFrame([{'Band_Unbalanced': 'Not Balanced'}])
        with patch.object(lb_service, '_read_frame', side_effect=[kpi, pd.DataFrame([ta_row()])]), \
             patch.object(lb_service, 'perform_feature_engineering', return_value=result), \
             patch.object(lb_service, 'analyze_worst_cells', return_value=result):
            payload = lb_service.run_lb_wcf('kpi.xlsx', 'ta.xlsx', {})
        self.assertTrue(payload['summary']['ta_input_used'])
        self.assertEqual((1, 2), (payload['summary']['ta_kpi_rows_matched'], payload['summary']['ta_kpi_rows_total']))
        self.assertIn('Unmatched rows are excluded', payload['summary']['warnings'][0])
        with patch.object(lb_service, '_read_frame', side_effect=[kpi, pd.DataFrame([{'Cell': 'A'}])]), \
             patch.object(lb_service, 'prepare_kpi_only_input', return_value=result), \
             patch.object(lb_service, 'analyze_worst_cells', return_value=result):
            payload = lb_service.run_lb_wcf('kpi.xlsx', 'ta.xlsx', {})
        self.assertFalse(payload['summary']['ta_input_used'])
        self.assertIsNone(payload['summary']['ta_kpi_rows_matched'])

    def test_preview_reports_partial_missing_and_duplicate_inputs(self):
        kpi = pd.DataFrame([{'Cell': 'A', 'Site': 'S', 'Band': 'L18'}, {'Cell': 'B', 'Site': 'S', 'Band': 'L21'}])
        with patch.object(lb_service, '_read_frame', side_effect=[kpi, pd.DataFrame([ta_row()])]):
            result = lb_service.preview_ta('kpi.xlsx', 'ta.xlsx')
        self.assertTrue(result['valid'])
        self.assertEqual((1, 2, 1), (result['matchedRows'], result['totalRows'], result['excludedRows']))
        with patch.object(lb_service, '_read_frame', side_effect=[kpi, pd.DataFrame([{'Cell': 'A'}])]):
            result = lb_service.preview_ta('kpi.xlsx', 'ta.xlsx')
        self.assertFalse(result['valid'])
        self.assertIn('Band', result['missingColumns'])
        with patch.object(lb_service, '_read_frame', side_effect=[kpi, pd.DataFrame([ta_row(), ta_row()])]):
            result = lb_service.preview_ta('kpi.xlsx', 'ta.xlsx')
        self.assertFalse(result['valid'])
        self.assertIn('duplicate', result['message'])


if __name__ == '__main__':
    unittest.main()
