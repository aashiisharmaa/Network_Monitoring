# Build and test automation — 27 November 2026

`.github/workflows/verify.yml` defines separate Java and frontend jobs on push, pull request and manual dispatch. The Java job runs the Maven test suite and preserves XML test reports. The frontend job installs the lockfile, runs ESLint, frontend tests and prediction-display tests, then builds the application. It does not deploy or access the local customer database.

Local verification: the Java suite discovered 227 tests, of which 164 passed and 63 were skipped because optional services, fixtures or environment variables were absent. The frontend suite passed 35 tests plus 2 prediction-display tests. Frontend lint passed with 15 existing warnings; a production build passed in the preceding verification. Workflow YAML parsed locally. These local results do not prove a hosted GitHub Actions run.

The frontend is a Git submodule in a separate repository. The workflow checks out the recorded submodule commit using `FRONTEND_READ_TOKEN` when provided, otherwise the repository's default GitHub token. If the frontend repository is private and the default token cannot read it, an administrator must provide a read-only secret with access to that repository. Pull requests from forks generally do not receive repository secrets. Both repositories' relevant commits and the updated submodule pointer must be pushed for hosted CI to test these local changes.

The workflow now also defines a separate disposable MySQL 8 service and two isolated schemas, bootstraps the project fixture and runs the database-backed suite. This job has not yet run on GitHub. It does not provision customer BRD files, SMTP, map provider credentials, production-scale data or a customer environment. Those tests remain skipped or require separate acceptance; a green CI result must not be presented as their completion. A hosted run remains planned.

The equivalent local isolated-MySQL project suite was rerun after this change: 227 tests, 220 passed, 7 skipped, zero failures or errors. This used a locally started disposable MySQL server; it is not a hosted workflow result.
