# Prediction workbench review — 26 November 2026

## Implemented

- The map's recommendation evidence panel shows the selected KPI and site files, loaded result count, displayed marker count, result truncation, suggested investigation, source reasons/evidence and location limitations. It flags filenames containing `synthetic` and sample fallback runs as demo data; filename-based detection is not an authoritative data classification mechanism.
- Recommendation markers are placed only at an exact matching source site or source cell in the selected, filtered site inventory. A site-level match is not proof that the specific cell is in the inventory. Unmatched results remain in the list; no unrelated fallback site is assigned. The separate worst-cell map layer retains its existing approximate-position behavior and needs its own review.
- The API returns `totalCount`, `truncated`, method and scope notes. Recommendation payloads include an algorithm version and limitations. Older persisted results are rebuilt when requested so they do not retain old unscoped context.
- Recommendation generation no longer enriches with unpinned global site/alarm records. It is KPI-only until explicitly scoped data selection and authorization can be designed. This is a safety tradeoff: site/neighbor/alarm enrichment is not currently supplied by this recommendation path.
- Fixed ordering of recommendation priority and score, and changed the no-triggered-rule explanation so missing evidence is not described as healthy. A proposed offload is phrased as an investigation before any operational change.
- LB model outputs no longer become claimed incident severity or outcome probability in the recommendation list. LB controls explain relative throughput quantile and distinguish current-data screening from validated forecasting.
- Removed automatic worst-cell fallback recommendations when a recommendation result is absent. Prediction fetch errors are shown instead of silently presenting another analysis as the requested result.

## Verification

- Targeted backend tests: `SitePredictionScreeningTest`, `KpiFileAccessFilterTest`, `UploadHistoryScopeTest` passed.
- Frontend prediction matching/evidence unit tests passed; targeted lint passed.
- Mocked Google Maps browser suite `scripts/test_map_browser.py` passed, including empty-result evidence panel. This is not a real-provider or production-volume check.
- Frontend production build passed with the existing large-bundle warning.
- Backend was rebuilt and restarted. Demo user file 108 returned six recommendations with version `kpi-only-v2`, method and limitations; limit 2 correctly returned truncation metadata. The same user was denied access to global Rwanda file 99 through the prediction endpoint.

## Remaining

Real customer thresholds and metric units need approval. Customer-specific model outcomes, false positives and accuracy are not validated. An input-readiness screen with dates, missing metrics and exact cell coverage is still needed; marker counts are not full cell-match coverage. The API returns at most 200 recommendations per request and has no result pagination. Map ranking and site identifiers still need customer UAT and high-volume profiling. Company isolation on unrelated legacy dashboard, KPI, site, uploads and report routes remains unverified/incomplete; this change must not be described as a full security remediation. Real OSS input, SMTP, production deployment, backup/recovery and customer sign-off remain separate work. User permission to show the Rwanda files does not turn synthetic data into customer evidence.
