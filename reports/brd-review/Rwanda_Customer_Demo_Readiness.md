# Rwanda customer demonstration: scope and data review

Reviewed 26 November 2026. Selected scope: all available portal features, using the already prepared Rwanda datasets. This is a preparation review, not customer acceptance or a current end-to-end portal test.

## Live checks on 26 November

- The user confirmed that the Rwanda files are approved for this customer's demonstration.
- The local frontend was started at `http://127.0.0.1:5173/`; the frontend and backend health endpoint returned HTTP 200.
- Read-only backend checks of Rwanda files returned: file 98, 67,668 records / 2,877 cells / 477 sites; file 99, 39,114 records / 90 cells / 10 sites; 30 dynamic KPI metrics for file 99. Site file 95 returned records. These API checks were anonymous and are not an authenticated Vinfocom browser test.
- With the company demo account, upload history returned only IDs 105/106/107 and its company-scoped dashboard returned zero records for Rwanda file 99. However, the same demo account could retrieve 30 dynamic KPI summaries for Rwanda file 99. **Cross-company KPI isolation is not complete; this is a customer-readiness blocker.** The unauthenticated dashboard and KPI reads above also demonstrate that protected exposure must be reviewed before any customer deployment.
- The demo account successfully read its own dashboard and KPI summaries, the synthetic national alarm summary and the existing report 2 PDF. The alarm endpoint denied access to company 999. These are endpoint checks, not complete browser or report-content acceptance.
- All 33 unmatched busy-hour cells and all 30 unmatched cells in each other KPI file use an L21 identifier. A sample of corresponding sites in the physical inventory lists L09/L18 cells but no L21 cell; obtain the correct L21 inventory or an approved mapping. Do not equate different bands by name alone.
- Actual OSS alarm files and approved classification/site mappings have not been supplied or validated for Rwanda. No real customer alarm summary can be confirmed yet.

## Proposed demonstration

| Feature | Data and approach | Readiness / limitation |
| --- | --- | --- |
| Login and uploads | Vinfocom account; review existing uploads. | Verify the account and permissions in the live portal before the meeting. |
| Dashboard and KPI analytics | Select one Rwanda KPI file at a time; use its historical date range. | Prepared data checked locally. Confirm actual dashboard values and approved KPI units/thresholds. |
| Map and sites | Site upload 95, paired with a selected Rwanda KPI upload. | Coordinates are present, but exact cell-name matches are incomplete; inspect the unmatched list. |
| Worst cell and RCA | Use a selected Rwanda KPI upload and review the relevant configuration. | Results and interpretation must be checked with customer-approved mappings and thresholds. |
| Predictions / load balancing | Selected Rwanda KPI upload and site file; optional TA input if available and appropriate. | Describe as recommendations/analysis; no validated future prediction accuracy is established. Check data coverage and limitations. |
| Alarms: native national and circle | Rwanda KPI/site files alone do not provide OSS alarm snapshots. | Requires actual OSS data and approved mappings/rules. Do not represent synthetic examples as Rwanda findings. |
| Reports and downloads | Generate or open a report for the selected data if supported. | Verify the live output, scope, partial-coverage warnings and date before presentation. |
| User administration / licensing | Show only if relevant to the customer and the authorized account. | Check access and avoid exposing credentials or unrelated company data. |

## Rwanda data profile

The following are fresh checks of prepared CSV files, not proof that the running database or dashboard currently contains identical data. Matching uses trimmed, case-insensitive exact cell-name comparisons against `Physical_sitedb_Rw__mapped.csv`; it does not reproduce every possible map matching heuristic.

| Dataset | Recorded upload ID | Rows | Distinct KPI cells | Exact matches to site file | Unmatched distinct cells | Dates |
| --- | ---: | ---: | ---: | ---: | ---: | --- |
| Physical site database | 95 | 5,102 | — | — | — | Not applicable |
| Busy hour | 98 | 67,668 | 2,877 | 2,844 | 33 | 17 Jan–7 Feb 2024 |
| Hourly | 99 | 39,114 | 90 | 60 | 30 | 17 Jan–7 Feb 2024 |
| Daily | 100 | 1,686 | 90 | 60 | 30 | 17 Jan–7 Feb 2024 |
| RSSI/CQI | 101 | 1,056 | 90 | 60 | 30 | 17–31 Jan 2024 |

The physical site file contains 5,102 distinct nonblank cell names; all 5,102 rows have numeric coordinates within global latitude/longitude ranges. This does not verify that coordinates are geographically correct or belong to the customer. All four KPI files have nonblank cell names and dates on the profiled rows; units, semantic mappings, actual timestamps and customer approval have not been validated. In the hourly file, numeric values were present for 39,093/39,114 DL PRB rows, 39,002/39,114 throughput rows, and 39,086/39,114 RRC setup success rows. Missing/non-numeric values must remain unassessed.

Review [unmatched cell names](Rwanda_Demo_Unmatched_Cells.csv) with the data owner before assuming they are absent from the network; aliases, naming conventions or different technology/site coverage may explain them. Do not silently change identifiers.

`C:/Users/Vinfocom/Downloads/Site_db_Template.csv` is a template: it contains three example data rows, followed by blank and optional-column instruction rows. It is not the Rwanda site database and needs cleaning and customer-supplied values before use as an import.

The source preparation notes record that all 477 busy-hour site names matched LTE site prefixes in the physical site file. That is a site-prefix check, not full cell-level matching. The original site uploads 94 and 95 overlap; do not add their row counts as unique inventory. Keep busy-hour, hourly, daily and RSSI/CQI files separate.

## Before the demonstration

1. Rwanda data presentation permission was confirmed by the user; ensure the presentation environment itself has appropriate access controls.
2. Resolve or document unmatched cell names with the data owner and confirm metric units and thresholds.
3. Frontend and backend now respond locally. Verify each screen using the intended Vinfocom login; the authenticated Vinfocom browser was not tested during this review.
4. With the intended Vinfocom login, verify upload IDs, run the dashboard, map, KPI, RCA, predictions and report flows and record observed results.
5. Request actual OSS alarms and approved classification/site mappings if the customer needs real native alarm summaries. Otherwise omit that result or explicitly label a synthetic demonstration and obtain permission before switching datasets.
6. Review cross-company access separately and agree on owners and dates for unresolved issues.

Sources: `reports/performance/rwanda-import-2026-11-19/README.md`, `reports/brd-review/portal-self-testing-2026-11-19.md`, and the prepared CSV files. The historical runtime notes do not replace a current live verification.
