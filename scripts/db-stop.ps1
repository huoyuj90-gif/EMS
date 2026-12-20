# 停止本机开发用 MySQL（mysqladmin shutdown，正常关闭 InnoDB）
$ErrorActionPreference = 'Stop'

$mysqladmin = 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysqladmin.exe'

if (-not (Get-NetTCPConnection -LocalPort 3306 -State Listen -ErrorAction SilentlyContinue)) {
    Write-Host 'MySQL 未在运行'
    exit 0
}

& $mysqladmin --user=root --password=123456 --host=127.0.0.1 --port=3306 --protocol=TCP shutdown
Write-Host 'MySQL 已停止'
