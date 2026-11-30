import tempfile
import unittest
from pathlib import Path
from evaluate_prediction_outcomes import evaluate


class OutcomeEvaluationTest(unittest.TestCase):
    def test_matched_metrics_missing_outcomes_and_equivalent_offsets(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            predictions = root / 'pred.csv'
            outcomes = root / 'out.csv'
            predictions.write_text('cell_id,as_of,predicted_issue\nA,2026-01-01T00:00:00Z,1\nB,2026-01-01T05:30:00+05:30,1\nC,2026-01-01T00:00:00Z,0\nD,2026-01-01T00:00:00Z,0\nE,2026-01-01T00:00:00Z,1\n', encoding='utf-8')
            outcomes.write_text('cell_id,as_of,window_end,recorded_at,observed_issue\na,2026-01-01T00:00:00Z,2026-01-02T00:00:00Z,2026-01-02T00:00:00Z,1\nb,2026-01-01T00:00:00Z,2026-01-02T00:00:00Z,2026-01-02T01:00:00Z,0\nc,2026-01-01T00:00:00Z,2026-01-02T00:00:00Z,2026-01-02T01:00:00Z,1\nd,2026-01-01T00:00:00Z,2026-01-02T00:00:00Z,2026-01-02T01:00:00Z,0\n', encoding='utf-8')
            result = evaluate(predictions, outcomes)
            self.assertEqual((1, 1, 1, 1), tuple(result[key] for key in ('true_positive', 'false_positive', 'false_negative', 'true_negative')))
            self.assertEqual(0.5, result['precision'])
            self.assertEqual(0.5, result['recall'])
            self.assertEqual(1, result['predictions_without_outcome'])
            self.assertEqual({'total': 3, 'matched': 2, 'without_outcome': 1}, result['decision_coverage']['positive'])
            self.assertEqual({'total': 2, 'matched': 2, 'without_outcome': 0}, result['decision_coverage']['negative'])
            self.assertTrue(any('bias' in warning for warning in result['warnings']))
            self.assertEqual(86400, result['outcome_window_seconds'])
            self.assertEqual(64, len(result['prediction_file_sha256']))

    def test_rejects_duplicate_unzoned_and_premature_outcome(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            p, o = root / 'p.csv', root / 'o.csv'
            p.write_text('cell_id,as_of,predicted_issue\nA,2026-01-01T00:00:00Z,1\na,2026-01-01T00:00:00Z,0\n', encoding='utf-8')
            o.write_text('cell_id,as_of,window_end,recorded_at,observed_issue\n', encoding='utf-8')
            with self.assertRaisesRegex(ValueError, 'duplicate'):
                evaluate(p, o)
            p.write_text('cell_id,as_of,predicted_issue\nA,2026-01-01T00:00:00,1\n', encoding='utf-8')
            with self.assertRaisesRegex(ValueError, 'offset'):
                evaluate(p, o)
            p.write_text('cell_id,as_of,predicted_issue\nA,2026-01-01T00:00:00Z,1\n', encoding='utf-8')
            o.write_text('cell_id,as_of,window_end,recorded_at,observed_issue\nA,2026-01-01T00:00:00Z,2026-01-02T00:00:00Z,2026-01-01T12:00:00Z,1\n', encoding='utf-8')
            with self.assertRaisesRegex(ValueError, 'recorded'):
                evaluate(p, o)

    def test_empty_evaluation_is_not_reported_as_zero_accuracy(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            p, o = root / 'p.csv', root / 'o.csv'
            p.write_text('cell_id,as_of,predicted_issue\nA,2026-01-01T00:00:00Z,1\n', encoding='utf-8')
            o.write_text('cell_id,as_of,window_end,recorded_at,observed_issue\n', encoding='utf-8')
            result = evaluate(p, o)
            self.assertEqual(0, result['matched'])
            self.assertIsNone(result['precision'])
            self.assertIsNone(result['recall'])
            self.assertTrue(any('No decisions matched' in warning for warning in result['warnings']))
            self.assertTrue(any('No negative decisions' in warning for warning in result['warnings']))
            p.write_text('cell_id,as_of,predicted_issue,predicted_issue\nA,2026-01-01T00:00:00Z,1,0\n', encoding='utf-8')
            with self.assertRaisesRegex(ValueError, 'duplicate column'):
                evaluate(p, o)

    def test_rejects_mixing_outcome_window_lengths(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            p, o = root / 'p.csv', root / 'o.csv'
            p.write_text('cell_id,as_of,predicted_issue\nA,2026-01-01T00:00:00Z,1\nB,2026-01-01T00:00:00Z,1\n', encoding='utf-8')
            o.write_text('cell_id,as_of,window_end,recorded_at,observed_issue\nA,2026-01-01T00:00:00Z,2026-01-02T00:00:00Z,2026-01-03T00:00:00Z,1\nB,2026-01-01T00:00:00Z,2026-01-03T00:00:00Z,2026-01-03T00:00:00Z,0\n', encoding='utf-8')
            with self.assertRaisesRegex(ValueError, 'different window lengths'):
                evaluate(p, o)

    def test_flagged_only_does_not_claim_recall(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            p, o = root / 'p.csv', root / 'o.csv'
            p.write_text('cell_id,as_of,predicted_issue\nA,2026-01-01T00:00:00Z,1\n', encoding='utf-8')
            o.write_text('cell_id,as_of,window_end,recorded_at,observed_issue\nA,2026-01-01T00:00:00Z,2026-01-02T00:00:00Z,2026-01-03T00:00:00Z,1\n', encoding='utf-8')
            result = evaluate(p, o)
            self.assertEqual(1, result['precision'])
            self.assertIsNone(result['recall'])
            self.assertTrue(any('recall is not reported' in warning for warning in result['warnings']))


if __name__ == '__main__':
    unittest.main()
