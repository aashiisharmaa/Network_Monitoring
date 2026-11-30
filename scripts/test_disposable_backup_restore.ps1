param([string]$MySqlBin = 'C:\Program Files\MySQL\MySQL Server 8.0\bin')

$ErrorActionPreference = 'Stop'
$server = Join-Path $MySqlBin 'mysqld.exe'
$client = Join-Path $MySqlBin 'mysql.exe'
$dump = Join-Path $MySqlBin 'mysqldump.exe'
$admin = Join-Path $MySqlBin 'mysqladmin.exe'
foreach ($path in @($server, $client, $dump, $admin)) {
    if (!(Test-Path -LiteralPath $path)) { throw "Required MySQL executable not found: $path" }
}
if (Get-NetTCPConnection -State Listen -LocalPort 13317 -ErrorAction SilentlyContinue) {
    throw 'Disposable test port 13317 is already in use; no server will be changed.'
}
$root = Join-Path (Resolve-Path (Join-Path $PSScriptRoot '..\backend-java')).Path ('target\backup-restore-drill-' + [guid]::NewGuid().ToString('N'))
$data = Join-Path $root 'data'
New-Item -ItemType Directory -Path $data -Force | Out-Null
$process = $null
$previousPassword = $env:MYSQL_PWD
$env:MYSQL_PWD = ''
$connection = @('--no-defaults', '--protocol=TCP', '--host=127.0.0.1', '--port=13317', '--user=root')
try {
    $init = Start-Process -FilePath $server -ArgumentList @('--no-defaults', '--initialize-insecure', ('--datadir="' + $data + '"'), '--console') -WindowStyle Hidden -Wait -PassThru -RedirectStandardOutput (Join-Path $root 'init.out.log') -RedirectStandardError (Join-Path $root 'init.err.log')
    if ($init.ExitCode -ne 0) { throw 'Disposable database initialization failed.' }
    $process = Start-Process -FilePath $server -ArgumentList @('--no-defaults', ('--datadir="' + $data + '"'), '--port=13317', '--bind-address=127.0.0.1', '--mysqlx=OFF', '--innodb-buffer-pool-size=32M', '--console') -WindowStyle Hidden -PassThru -RedirectStandardOutput (Join-Path $root 'server.out.log') -RedirectStandardError (Join-Path $root 'server.err.log')
    $deadline = [DateTime]::UtcNow.AddSeconds(45)
    do {
        if ($process.HasExited) { throw 'Disposable MySQL exited before becoming ready.' }
        $listener = Get-NetTCPConnection -State Listen -LocalPort 13317 -ErrorAction SilentlyContinue
        if ($listener) {
            $owner = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
            if ($owner.ProcessId -ne $process.Id -and !($owner.ParentProcessId -eq $process.Id -and $owner.ExecutablePath -eq $server -and $owner.CommandLine.Contains($data))) { throw 'Test port owner is not the disposable server.' }
            break
        }
        Start-Sleep -Milliseconds 250
    } while ([DateTime]::UtcNow -lt $deadline)
    if (!$listener) { throw 'Disposable MySQL did not become ready.' }
    $sql = "CREATE DATABASE backup_source; CREATE DATABASE backup_restore; CREATE TABLE backup_source.example (id INT PRIMARY KEY, label VARCHAR(80), amount DECIMAL(8,2), value BLOB, INDEX idx_label(label)) ENGINE=InnoDB; INSERT INTO backup_source.example VALUES (1,'Site-A',12.50,UNHEX('00FF')), (2,'Site-B',NULL,UNHEX('4142'));"
    & $client @connection "--execute=$sql"
    if ($LASTEXITCODE -ne 0) { throw 'Could not prepare the disposable fixture.' }
    $backup = Join-Path $root 'synthetic-fixture.sql'
    & $dump @connection '--single-transaction' '--skip-lock-tables' '--no-tablespaces' '--hex-blob' ("--result-file=$backup") 'backup_source'
    if ($LASTEXITCODE -ne 0 -or !(Test-Path -LiteralPath $backup)) { throw 'Disposable fixture backup failed.' }
    Get-Content -LiteralPath $backup -Raw | & $client @connection 'backup_restore'
    if ($LASTEXITCODE -ne 0) { throw 'Disposable fixture restore failed.' }
    $validation = "SELECT COUNT(*) FROM backup_restore.example r JOIN backup_source.example s ON r.id=s.id AND r.label=s.label AND r.amount <=> s.amount AND r.value <=> s.value; SELECT COUNT(*) FROM information_schema.statistics WHERE table_schema='backup_restore' AND table_name='example' AND index_name='idx_label'; SELECT COUNT(*) FROM backup_restore.example;"
    $checks = @(& $client @connection '--batch' '--skip-column-names' "--execute=$validation")
    if ($LASTEXITCODE -ne 0 -or $checks.Count -ne 3 -or $checks[0] -ne '2' -or $checks[1] -ne '1' -or $checks[2] -ne '2') { throw "Restored fixture check failed (row matches, index count, row count): $($checks -join ', ')." }
    Write-Output "PASS: restored both synthetic rows, null and binary values, and index. Evidence: $root"
} finally {
    if ($process -and !$process.HasExited) {
        $listener = Get-NetTCPConnection -State Listen -LocalPort 13317 -ErrorAction SilentlyContinue
        if ($listener) {
            $owner = Get-CimInstance Win32_Process -Filter "ProcessId=$($listener.OwningProcess)"
            if ($owner.ProcessId -eq $process.Id -or ($owner.ParentProcessId -eq $process.Id -and $owner.ExecutablePath -eq $server -and $owner.CommandLine.Contains($data))) { & $admin @connection 'shutdown' }
        }
        if (!$process.WaitForExit(10000)) { Stop-Process -Id $process.Id -Force }
    }
    $env:MYSQL_PWD = $previousPassword
}
