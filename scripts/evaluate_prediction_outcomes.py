"""Evaluate explicitly labelled screening decisions against later observed outcomes.

This does not generate ground truth, approve thresholds or validate model probabilities.
Only exact (cell_id, as_of) pairs are joined. All times require an explicit UTC offset.
"""
import argparse
import csv
import hashlib
import json
from datetime import datetime, timezone
from pathlib import Path


def digest(path):
    result = hashlib.sha256()
    with path.open('rb') as stream:
        for part in iter(lambda: stream.read(1024 * 1024), b''):
            result.update(part)
    return result.hexdigest()


def timestamp(value, label):
    try:
        parsed = datetime.fromisoformat(value.strip().replace('Z', '+00:00'))
    except (AttributeError, ValueError) as exc:
        raise ValueError(f'{label} must be an ISO timestamp with an explicit offset') from exc
    if parsed.tzinfo is None or parsed.utcoffset() is None:
        raise ValueError(f'{label} must have an explicit UTC offset')
    return parsed.astimezone(timezone.utc)


def flag(value, label):
    if value not in ('0', '1'):
        raise ValueError(f'{label} must be 0 or 1')
    return int(value)


def read_records(path, outcome=False):
    required = {'cell_id', 'as_of', 'observed_issue', 'window_end', 'recorded_at'} if outcome else {'cell_id', 'as_of', 'predicted_issue'}
    records = {}
    with path.open(encoding='utf-8-sig', newline='') as stream:
        reader = csv.DictReader(stream)
        if reader.fieldnames and len(set(reader.fieldnames)) != len(reader.fieldnames):
            raise ValueError(f'{path.name}: duplicate column headers are not allowed')
        if not required.issubset(reader.fieldnames or []):
            raise ValueError(f'{path.name}: required columns: {", ".join(sorted(required))}')
        for line, row in enumerate(reader, 2):
            cell = (row.get('cell_id') or '').strip().casefold()
            if not cell:
                raise ValueError(f'{path.name} row {line}: cell_id is required')
            as_of = timestamp(row.get('as_of'), f'{path.name} row {line} as_of')
            key = (cell, as_of)
            if key in records:
                raise ValueError(f'{path.name} row {line}: duplicate cell and as_of')
            if outcome:
                window_end = timestamp(row.get('window_end'), f'{path.name} row {line} window_end')
                recorded = timestamp(row.get('recorded_at'), f'{path.name} row {line} recorded_at')
                if window_end <= as_of or recorded < window_end:
                    raise ValueError(f'{path.name} row {line}: outcome window must end after as_of and be recorded at or after its end')
                if recorded > datetime.now(timezone.utc):
                    raise ValueError(f'{path.name} row {line}: recorded_at cannot be in the future')
                records[key] = (flag((row.get('observed_issue') or '').strip(), f'{path.name} row {line} observed_issue'),
                                (window_end - as_of).total_seconds())
            else:
                records[key] = flag((row.get('predicted_issue') or '').strip(), f'{path.name} row {line} predicted_issue')
    return records


def ratio(numerator, denominator):
    return numerator / denominator if denominator else None


def evaluate(predictions_path, outcomes_path):
    predictions = read_records(predictions_path)
    outcomes = read_records(outcomes_path, outcome=True)
    matched = predictions.keys() & outcomes.keys()
    horizons = {outcomes[k][1] for k in matched}
    if len(horizons) > 1:
        raise ValueError('Matched outcomes use different window lengths; evaluate each horizon separately')
    tp = sum(predictions[k] == 1 and outcomes[k][0] == 1 for k in matched)
    fp = sum(predictions[k] == 1 and outcomes[k][0] == 0 for k in matched)
    fn = sum(predictions[k] == 0 and outcomes[k][0] == 1 for k in matched)
    tn = sum(predictions[k] == 0 and outcomes[k][0] == 0 for k in matched)
    unmatched = predictions.keys() - outcomes.keys()
    warnings = []
    if not matched:
        warnings.append('No decisions matched an outcome; no accuracy assessment is possible.')
    if unmatched:
        warnings.append('Unmatched decisions can bias reported metrics; investigate outcome coverage by decision class.')
    if predictions and not any(value == 0 for value in predictions.values()):
        warnings.append('No negative decisions were supplied; false negatives and recall cannot be assessed for the full population.')
    if predictions and not any(value == 1 for value in predictions.values()):
        warnings.append('No positive decisions were supplied; precision cannot be assessed.')
    if matched and not any(predictions[k] == 0 for k in matched):
        warnings.append('No negative decisions have matched outcomes; recall is not reported.')
    return {
        'generated_at_utc': datetime.now(timezone.utc).isoformat(),
        'prediction_file_sha256': digest(predictions_path), 'outcome_file_sha256': digest(outcomes_path),
        'join': 'case-insensitive trimmed cell_id and exact as_of instant',
        'outcome_window_seconds': next(iter(horizons)) if horizons else None,
        'predictions': len(predictions), 'outcomes': len(outcomes), 'matched': len(matched),
        'predictions_without_outcome': len(predictions.keys() - outcomes.keys()),
        'outcomes_without_prediction': len(outcomes.keys() - predictions.keys()),
        'decision_coverage': {
            'positive': {'total': sum(v == 1 for v in predictions.values()),
                         'matched': sum(predictions[k] == 1 for k in matched),
                         'without_outcome': sum(predictions[k] == 1 for k in unmatched)},
            'negative': {'total': sum(v == 0 for v in predictions.values()),
                         'matched': sum(predictions[k] == 0 for k in matched),
                         'without_outcome': sum(predictions[k] == 0 for k in unmatched)},
        },
        'true_positive': tp, 'false_positive': fp, 'false_negative': fn, 'true_negative': tn,
        'precision': ratio(tp, tp + fp), 'recall': ratio(tp, tp + fn) if any(predictions[k] == 0 for k in matched) else None,
        'specificity': ratio(tn, tn + fp), 'observed_issue_rate': ratio(tp + fn, len(matched)),
        'warnings': warnings,
        'limitations': ['Labels and outcome definitions must be independently reviewed.',
                        'Results cover matched records only; missing outcomes are not assumed negative.',
                        'This evaluates binary screening decisions, not probability calibration or causal impact.'],
    }


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--predictions', type=Path, required=True)
    parser.add_argument('--outcomes', type=Path, required=True)
    parser.add_argument('--output', type=Path, required=True)
    args = parser.parse_args()
    result = evaluate(args.predictions, args.outcomes)
    args.output.parent.mkdir(parents=True, exist_ok=True)
    with args.output.open('x', encoding='utf-8') as stream:
        json.dump(result, stream, indent=2)
        stream.write('\n')
    print(f"Evaluated {result['matched']} exact matched records; {result['predictions_without_outcome']} predictions lack outcomes. Output: {args.output}")


if __name__ == '__main__':
    main()
