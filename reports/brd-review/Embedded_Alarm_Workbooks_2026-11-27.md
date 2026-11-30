# Embedded alarm workbook review — 27 November 2026

The three workbooks embedded in the supplied Alarm Monitoring BRD were extracted to the ignored local performance evidence folder. They are historical examples, not a current snapshot or an approved customer configuration. The original Word file was not changed. The existing BRD review already used the examples to develop the alarm workflow; this review adds a repeatable check against the supplied files.

| Workbook | Use | Read-only preview result |
| --- | --- | --- |
| National/zone example | National summary and underlying mixed-OEM alarm examples, including hidden sheets | `Unique_Alarm`: 443 syntactically valid, 98 rejected for missing alarm text. |
| Circle example | Circle report template, alarm dump and down-site examples | `Alarm Dump`: 109 syntactically valid, 0 rejected. |
| 2G example | BSC/BTS/TRX alarm format example | `Sheet1`: 22 syntactically valid, 0 rejected. |

The previews supplied 4G for the first two sheets and 2G for the last, used Nokia as a test fallback for the circle and 2G examples, and used Asia/Kolkata as a test timezone. These are test assumptions, not verified source metadata. A valid row only meets the input contract; every sample remains `UNMAPPED` until customer rules are supplied. No data was inserted into the portal, and no customer totals were certified.

The circle workbook's `Critical Alarms` sheet has 1 Minor, 7 Major and 4 Critical source severities, and 9 negative cached ageing values. Its `Alarm Dump` has 109 cached spreadsheet errors, and the national workbook contains formula cells and hidden supporting sheets. Do not treat sheet names, cached formulas or example totals as authoritative classifications or current site status.

The aggregate profile is `reports/performance/brd-workbooks-2026-11-27/profile.json`. Re-run the read-only parser check with `ALARM_BRD_WORKBOOK_DIR` set to the extracted workbook directory and Maven test `AlarmBrdWorkbookTest`. `scripts/profile_alarm_brd.py` can regenerate the aggregate profile from a readable local copy of the document. It does not execute formulas or upload data.

Customer approval is still needed for alarm catalogue and inclusion rules, site/circle mappings, source timezone, actual feed and lifecycle semantics, recipients, escalation policy and report reconciliation. These examples do not replace the Rwanda KPI/site inputs or customer UAT.
