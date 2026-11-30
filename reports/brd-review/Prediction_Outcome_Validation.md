# Prediction outcome validation

`scripts/evaluate_prediction_outcomes.py` compares explicitly labelled binary screening decisions with independently recorded later outcomes. It is an evaluation aid; it does not generate labels, freeze a historical model run or establish customer acceptance.

Inputs are UTF-8 CSV files:

- Decisions: `cell_id,as_of,predicted_issue`, where `predicted_issue` is `1` for a positive screening decision or `0` for a negative decision.
- Outcomes: `cell_id,as_of,window_end,recorded_at,observed_issue`, where `observed_issue` is `1` or `0` according to a separately defined, reviewed outcome. The outcome period starts at `as_of`, must end later, and must be recorded at or after its end and no later than the system clock.
- Times must be ISO timestamps with an explicit offset. Records join only on trimmed, case-insensitive cell identifier and the same `as_of` instant. Duplicate keys or column names and invalid labels are rejected.

The JSON output contains input file hashes, matched and unmatched counts, coverage by positive and negative decision, confusion-matrix counts, precision, recall, specificity, observed issue rate and the matched outcome-window length. Warnings highlight missing outcomes, no matches and absent decision classes; compare coverage across classes because missing outcomes can bias results. It rejects mixed window lengths in matched records; evaluate different horizons separately. Undefined ratios are `null`; recall is also suppressed when no negative decisions have matched outcomes. Missing outcomes are not treated as negative. The output file must not already exist. Label definitions, representation of `OBSERVE` and the measurement horizon must be agreed before using customer results. Source decisions must be captured before the outcome window and kept with their run and input versions; this utility cannot verify that from CSV timestamps alone.

Synthetic demonstration, from the workspace root:

```powershell
python scripts/evaluate_prediction_outcomes.py --predictions reports/brd-review/fixtures/synthetic-prediction-decisions.csv --outcomes reports/brd-review/fixtures/synthetic-prediction-outcomes.csv --output reports/performance/prediction-validation-2026-11-27/new-synthetic-evaluation.json
python scripts/test_evaluate_prediction_outcomes.py
```

The supplied four-row example is synthetic and demonstrates only the calculation. It provides no evidence of Rwanda/customer accuracy, forecast probability calibration, causality or operational benefit. The current recommendation flow does not yet provide a durable automatically frozen decision-and-input history, and genuine later outcomes and reviewed outcome rules are still required. Keep the tracker item Planned until those have been obtained and evaluated.
