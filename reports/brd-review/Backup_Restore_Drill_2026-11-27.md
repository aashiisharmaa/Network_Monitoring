# Disposable backup and restore drill — 27 November 2026

Run `scripts/test_disposable_backup_restore.ps1` from the repository root on Windows with MySQL 8 installed at its default path. The script refuses to reuse port 13317, initializes its own temporary server under `backend-java/target/`, creates synthetic source and restore schemas, dumps the source, restores it and checks row values and an index. It shuts down only its verified test server and retains the fixture dump and logs for inspection. It does not read or modify the application database.

The first test exposed corruption of a synthetic binary value when the dump was piped through PowerShell as text. Adding `--hex-blob` to the drill's dump command fixed that specific fixture. The final run restored both rows, including a null and binary values, and the index. Evidence is in `backend-java/target/backup-restore-drill-b83c90bb200f44aab310e3d9ec1680fd/`.

This verifies a small local fixture only. It is not a production backup recipe or a successful restoration of the portal: real schema, consistent application files and database state, production data, secrets, environment configuration, restoration time and recovery objectives still require a planned customer-environment drill. Avoid assuming that this limited result validates other backup scripts or arbitrary encodings.
