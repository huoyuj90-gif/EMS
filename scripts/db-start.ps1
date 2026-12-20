# 本机开发用 MySQL 8.4（免安装版，无 Windows 服务，按需启停）
#
# 启动： powershell -ExecutionPolicy Bypass -File scripts/db-start.ps1
# 停止： powershell -ExecutionPolicy Bypass -File scripts/db-stop.ps1
# 建库： powershell -ExecutionPolicy Bypass -File scripts/db-init.ps1
#
# 连接信息：127.0.0.1:3306，用户 root，密码 123456（仅本机开发，生产请改）
$ErrorActionPreference = 'Stop'

$mysqld = 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysqld.exe'
$ini = 'C:\Users\Lenovo\tools\mysql-ems.ini'

if (-not (Test-Path -LiteralPath $mysqld)) {
    throw "未找到 mysqld.exe：$mysqld（先运行 winget install Oracle.MySQL）"
}
if (-not (Test-Path -LiteralPath $ini)) {
    throw "未找到配置文件：$ini"
}

if (Get-NetTCPConnection -LocalPort 3306 -State Listen -ErrorAction SilentlyContinue) {
    Write-Host 'MySQL 已在 127.0.0.1:3306 监听，无需重复启动'
    exit 0
}

Start-Process -FilePath $mysqld -ArgumentList "--defaults-file=$ini" -WindowStyle Hidden
for ($i = 0; $i -lt 40; $i++) {
    Start-Sleep -Milliseconds 500
    if (Get-NetTCPConnection -LocalPort 3306 -State Listen -ErrorAction SilentlyContinue) {
        Write-Host 'MySQL 已启动：127.0.0.1:3306（root / 123456）'
        exit 0
    }
}
throw 'MySQL 启动超时，请查看 C:\Users\Lenovo\tools\mysql-data\mysql-error.log'
