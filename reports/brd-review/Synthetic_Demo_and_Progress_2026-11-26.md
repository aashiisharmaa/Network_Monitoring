# Synthetic demo and implementation progress — 26 November 2026

## Synthetic demonstration data

All files under `reports/performance/synthetic-demo-2026-11-26/` are invented test data. They are not Rwanda customer measurements, approved customer thresholds or evidence of real network performance. Do not merge them into customer inventory or present them as customer findings.

The existing demo company has site file **105** and alarm file **107**. A new, explicitly synthetic load-balancing KPI file was uploaded to the demo company as **108** (`SYNTHETIC_kpi_lb_hourly.csv`): 1,152 observations across 3 sites and 6 cells, dated 12–19 November 2026. Dashboard and dynamic KPI summary API checks returned expected data. File 106 remains the earlier demo KPI dataset.

For load-balancing analysis, select demo site file 105 and KPI file 108, then use `reports/performance/synthetic-demo-2026-11-26/SYNTHETIC_timing_advance.csv` as the optional TA file. A live API run using both methods and quantile 0.1 completed with 48 output rows, 2 unbalanced, and TA input used. This is a calculation on a small synthetic dataset; it does not establish model accuracy or customer suitability. The synthetic national/circle summary is configured separately and was already present in the demo company; it is not a Rwanda OSS summary.

## Work completed and checked

- Added persisted-user, active-role and upload-company access checks for `/kpi/dynamic/*` and `/site-prediction/*`. Backend was rebuilt and restarted. Live checks: unauthenticated dynamic summary 401; demo user accessing Rwanda file 99 dynamic summary 403; demo user accessing own file 106 dynamic summary 200; demo user requesting prediction for file 99 403. Unit tests also cover an active Super Admin and blocked user. The Vinfocom browser session itself was not checked.
- Existing file-history filtering remains in place. **This does not secure all legacy endpoints.** Dashboard, upload, sites and other KPI/report routes still require a comprehensive authorization audit and negative tests before customer deployment.
- Corrected passing of quantile zero in the map analysis request and synthetic fallback, including the explanatory message. A zero-quantile API run completed; the UI path was lint/build checked but not interactively browser-tested.
- Added an explicit synthetic fallback warning in LB controls and synthetic-source wording in map PDF export. This does not automatically label every uploaded synthetic dataset throughout every screen.
- Targeted backend tests `KpiFileAccessFilterTest` and `UploadHistoryScopeTest` passed. All 35 frontend unit tests and targeted lint passed. The frontend production build passed with its existing large-bundle warning before the final small labeling and fallback changes; those changes were subsequently linted.

## Still open

The other tracker items remain open: comprehensive company isolation, readiness and matching UI, evidence-rich prediction details, customer-approved rules and mapping, real outcome validation, production-scale performance and security checks, real OSS configuration, actual SMTP acceptance, customer UAT, backups and recovery. Synthetic data cannot establish customer approval, real prediction accuracy or production readiness. The Rwanda L21 inventory mismatch remains unresolved; synthetic site/TA values must not be used to fill it.

Frontend is available at `http://127.0.0.1:5173/`; the synthetic company is accessed with the dedicated local demo account at `http://localhost:5173/`. Browser sessions are separate by hostname. Do not share credentials in a customer-facing report.
