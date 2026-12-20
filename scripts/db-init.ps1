# 建库/重建库：执行 docs/design/schema.sql（19 张表，含 V1.1 的 PM 表）
# 注意：schema.sql 内含 DROP TABLE，重跑会清空数据
$ErrorActionPreference = 'Stop'

$mysql = 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe'
$schema = Join-Path $PSScriptRoot '..\docs\design\schema.sql'
$schema = (Resolve-Path $schema).Path.Replace('\', '/')

if (-not (Get-NetTCPConnection -LocalPort 3306 -State Listen -ErrorAction SilentlyContinue)) {
    throw 'MySQL 未运行，先执行 scripts/db-start.ps1'
}

& $mysql --user=root --password=123456 --host=127.0.0.1 --port=3306 --protocol=TCP --execute="source $schema"
if ($LASTEXITCODE -ne 0) {
    throw "schema.sql 执行失败，退出码 $LASTEXITCODE"
}

& $mysql --user=root --password=123456 --host=127.0.0.1 --port=3306 --protocol=TCP --database=ems `
    --execute="SELECT COUNT(*) AS table_count FROM information_schema.tables WHERE table_schema='ems';"
Write-Host '建库完成（期望 table_count = 19）'
