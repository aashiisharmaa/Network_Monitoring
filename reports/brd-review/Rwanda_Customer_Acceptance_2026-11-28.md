# Rwanda portal customer acceptance

Status: **Not performed / not accepted**. This is a test record for the customer and implementation team, not evidence of acceptance. Do not enter credentials or sensitive data in this document.

## Session details

| Field | Record |
| --- | --- |
| Environment / application version | Pending |
| Date and timezone | Pending |
| Customer representative and role | Pending |
| Implementation tester and role | Pending |
| Authorized account / company | Pending; record account identifier only |
| KPI upload IDs, site upload ID, date range | Pending; confirm in the environment |
| Data origin and approval to show | Rwanda files approved for demonstration by the requesting user; verify source and scope for acceptance. Synthetic data must be identified separately. |
| Evidence location | Pending; restrict access to customer information |

## Entry conditions

- Deploy and verify the access-control fix described in `Tracker_Work_2026-11-27.md` before customer access. A complete cross-company review is still pending.
- Confirm the selected uploads and historical date coverage in the target environment. Prepared-file profiles do not establish the live database state.
- Agree KPI mappings, units, targets and operators using `Rwanda_KPI_Threshold_Review_2026-11-28.xlsx`. Resolve or explicitly record the unmatched site/cell identifiers.
- For real alarm acceptance, obtain actual OSS data and approved classification, site and circle mappings. Historical BRD examples are not customer alarm findings.
- Confirm the environment, version, accounts and permissions. Tests that modify settings or data require an isolated test scope and an agreed restoration plan.

## Acceptance cases

Record **Pass**, **Fail**, **Blocked** or **Not run**, along with actual results and evidence. Expected results are proposed criteria, not evidence that they have been met.

| ID | Workflow and action | Expected result | Status / actual result / evidence |
| --- | --- | --- | --- |
| UAT-01 | Sign in as the authorized company user and inspect upload history. | Only uploads authorized for that company are available; the selected account and dataset are identified. | Not run |
| UAT-02 | Attempt read access to a separately provisioned foreign-company file and an unscoped KPI request with an unrelated owned site file ID. | Requests are denied; no foreign records or aggregates are returned. Test with non-sensitive isolated data. | Not run |
| UAT-03 | Select a Rwanda KPI file on the dashboard, then choose a second file. | Counts and metrics correspond to the selected upload and agreed date scope; compare against independently prepared source totals. | Not run |
| UAT-04 | Review KPI values, missing values, units and threshold indicators. | Values and direction match approved metric definitions and targets; missing values are not presented as valid measurements. | Not run |
| UAT-05 | Select the site file and KPI file on the map; inspect matched and unmatched cells. | Locations and cell relationships match approved inventory; unresolved cells are visible for review and are not silently mapped to another band. | Not run |
| UAT-06 | Open worst-cell and RCA analysis for a selected file and site. | Results show their scope and evidence; customer checks calculations and interpretation against agreed definitions. | Not run |
| UAT-07 | Inspect prediction readiness and run load-balancing analysis on a suitable dataset. | Inputs, settings and coverage are clear; results are labelled as recommendations, not validated future outcomes. | Not run |
| UAT-08 | If an appropriate timing-advance file is available, preview it and run the analysis. | Missing fields and unmatched records are disclosed; compare preview and run counts and investigate differences. Preview does not approve units. | Not run |
| UAT-09 | Open native alarm national and circle summaries with authorized real OSS data and approved rules. | Counts reconcile to source evidence and agreed site/circle classification; synthetic demonstrations are clearly identified. | Not run |
| UAT-10 | Download the relevant reports and evidence. | File opens, identifies the selected scope and period, and agrees with the displayed data and approved definitions. | Not run |
| UAT-11 | With an authorized admin in an isolated scope, review user roles and threshold configuration. | Permissions and changes follow agreed access policy; unauthorized users cannot perform admin actions. Record and restore any approved test changes. | Not run |
| UAT-12 | Exercise customer browser and map provider in the intended network environment. | Required screens and map load successfully and are usable; capture browser, network and version details. | Not run |

## Issues and decision

| Issue / case | Severity and impact | Owner | Evidence | Resolution and retest |
| --- | --- | --- | --- | --- |
| Pending | Pending | Pending | Pending | Pending |

Customer acceptance decision: **Pending**. Record the decision, scope, remaining exceptions, customer representative and date only after the customer reviews the actual results. A passed local automated test or demonstration permission is not customer sign-off.
