# EMS M1 验收脚本（AC-01 ~ AC-03），只依赖 PowerShell 7 + 已启动的后端
# 用法：pwsh -File scripts/api-smoke.ps1 [-BaseUrl http://127.0.0.1:8080/api]
param(
    [string]$BaseUrl = 'http://127.0.0.1:8080/api'
)

$ErrorActionPreference = 'Stop'
$script:pass = 0
$script:fail = 0
$suffix = Get-Date -Format 'HHmmss'

function Check([string]$name, [bool]$condition, [string]$detail = '') {
    if ($condition) {
        $script:pass++
        Write-Host "  [PASS] $name" -ForegroundColor Green
    }
    else {
        $script:fail++
        Write-Host "  [FAIL] $name  $detail" -ForegroundColor Red
    }
}

function Call([string]$method, [string]$path, [string]$token, $body) {
    $headers = @{}
    if ($token) { $headers['Authorization'] = "Bearer $token" }
    $params = @{
        Method             = $method
        Uri                = "$BaseUrl$path"
        Headers            = $headers
        SkipHttpErrorCheck = $true
        UseBasicParsing    = $true
        TimeoutSec         = 20
    }
    if ($null -ne $body) {
        $params['ContentType'] = 'application/json; charset=utf-8'
        $params['Body'] = ($body | ConvertTo-Json -Depth 6 -Compress)
    }
    $resp = Invoke-WebRequest @params
    $json = $null
    try { $json = $resp.Content | ConvertFrom-Json } catch { }
    [pscustomobject]@{
        Status      = [int]$resp.StatusCode
        Json        = $json
        Content     = $resp.Content
        ContentType = [string]$resp.Headers['Content-Type']
        Bytes       = $resp.RawContentLength
    }
}

function Login([string]$username, [string]$password = '123456') {
    $r = Call 'POST' '/auth/login' $null @{ username = $username; password = $password }
    if ($r.Status -eq 200) { return $r.Json.data.token }
    return $null
}

Write-Host "== AC-01 登录与鉴权 ==" -ForegroundColor Cyan
$accounts = @(
    @{ u = 'admin'; role = 'ADMIN' }, @{ u = 'equip'; role = 'EQUIP_MANAGER' },
    @{ u = 'tech01'; role = 'TECHNICIAN' }, @{ u = 'tech02'; role = 'TECHNICIAN' },
    @{ u = 'op01'; role = 'OPERATOR' }, @{ u = 'sup01'; role = 'OPERATOR' },
    @{ u = 'op02'; role = 'OPERATOR' }
)
$tokens = @{}
foreach ($a in $accounts) {
    $r = Call 'POST' '/auth/login' $null @{ username = $a.u; password = '123456' }
    $ok = ($r.Status -eq 200 -and $r.Json.data.user.role -eq $a.role -and $r.Json.data.user.roleLabel)
    Check "账号 $($a.u) 登录成功且角色为 $($a.role)" $ok "status=$($r.Status)"
    if ($r.Status -eq 200) { $tokens[$a.u] = $r.Json.data.token }
}
$admin = $tokens['admin']; $equip = $tokens['equip']; $op01 = $tokens['op01']; $tech01 = $tokens['tech01']

$wrong = Call 'POST' '/auth/login' $null @{ username = 'op01'; password = 'bad-password' }
$unknown = Call 'POST' '/auth/login' $null @{ username = 'no-such-user'; password = 'bad-password' }
Check '错误密码返回 401' ($wrong.Status -eq 401) "status=$($wrong.Status)"
Check '错误密码与不存在账号提示一致（不泄露账号存在性）' ($wrong.Json.message -eq $unknown.Json.message) "$($wrong.Json.message) vs $($unknown.Json.message)"

$anon = Call 'GET' '/auth/me' $null $null
Check '未登录访问接口返回 401' ($anon.Status -eq 401) "status=$($anon.Status)"

$forbidden = Call 'GET' '/system/users' $op01 $null
Check '生产人员访问用户管理接口返回 403' ($forbidden.Status -eq 403) "status=$($forbidden.Status)"
$forbidden2 = Call 'POST' '/locations' $op01 @{ parentId = 0; name = 'X'; code = 'X1'; sortOrder = 1 }
Check '生产人员新增位置返回 403' ($forbidden2.Status -eq 403) "status=$($forbidden2.Status)"
$forbidden3 = Call 'POST' '/equipments' $admin @{ name = 'X'; categoryId = 1; locationId = 4 }
Check 'ADMIN 无设备维护权（设备新增仅 EQUIP_MANAGER）返回 403' ($forbidden3.Status -eq 403) "status=$($forbidden3.Status)"

Write-Host "== AC-02 数据权限隔离 ==" -ForegroundColor Cyan
$page01 = Call 'GET' '/equipments?pageNum=1&pageSize=50' $op01 $null
$allSameDept = $true
foreach ($row in $page01.Json.data.list) { if ($row.deptId -ne 1) { $allSameDept = $false } }
Check 'op01 设备列表仅含一车间（deptId=1）' ($page01.Status -eq 200 -and $allSameDept) "total=$($page01.Json.data.total)"

$page02 = Call 'GET' '/equipments?pageNum=1&pageSize=50' $tokens['op02'] $null
$allDept2 = $true
foreach ($row in $page02.Json.data.list) { if ($row.deptId -ne 2) { $allDept2 = $false } }
Check 'op02 设备列表仅含二车间（deptId=2）' ($page02.Status -eq 200 -and $allDept2) "total=$($page02.Json.data.total)"

$otherDeptEquipment = $null
foreach ($row in $page02.Json.data.list) { if ($row.deptId -eq 2) { $otherDeptEquipment = $row; break } }
if ($otherDeptEquipment) {
    $cross = Call 'GET' "/equipments/$($otherDeptEquipment.id)" $op01 $null
    Check 'op01 跨车间按 ID 访问设备返回 403' ($cross.Status -eq 403) "status=$($cross.Status)"
}
else {
    Check 'op01 跨车间按 ID 访问设备返回 403' $false '二车间无设备数据，无法验证'
}

$pageAll = Call 'GET' '/equipments?pageNum=1&pageSize=50' $admin $null
Check '分页响应字段为 list/total/pageNum/pageSize' (
    $pageAll.Json.data.PSObject.Properties.Name -contains 'list' -and
    $pageAll.Json.data.PSObject.Properties.Name -contains 'total' -and
    $pageAll.Json.data.PSObject.Properties.Name -contains 'pageNum' -and
    $pageAll.Json.data.PSObject.Properties.Name -contains 'pageSize'
) '字段缺失'

Write-Host "== AC-03 设备台账 ==" -ForegroundColor Cyan
$tree = Call 'GET' '/locations/tree' $admin $null
$levels = @()
function Collect-Levels($nodes) {
    foreach ($n in $nodes) { $script:levels += $n.level; Collect-Levels $n.children }
}
$levels = @()
Collect-Levels $tree.Json.data
Check '位置树三级结构（level 1/2/3）' ($levels -contains 1 -and $levels -contains 2 -and $levels -contains 3) ($levels -join ',')

$line = (Call 'GET' '/locations/tree' $equip $null).Json.data[0].children[0].children[0]
Check '存在三级产线可用于挂设备' ($null -ne $line -and $line.level -eq 3) ''

$createEq = Call 'POST' '/equipments' $equip @{
    name = "冒烟测试设备$suffix"; categoryId = 1; locationId = $line.id
    model = 'SMOKE-1'; manufacturer = '验收脚本'; purchaseDate = '2024-06-01'; remark = 'M1 验收'
}
Check '新增设备成功' ($createEq.Status -eq 200) "status=$($createEq.Status) msg=$($createEq.Json.message)"
$created = $createEq.Json.data
Check '设备编码按 EQ-分类码-序号 自动生成' ($created.code -match '^EQ-CNC-\d{4}$') $created.code
Check '新增设备默认状态为运行中' ($created.status -eq 'RUNNING' -and $created.manualMaintenance -eq $false) $created.status
Check '设备带出位置全路径' ([bool]$created.locationPath) $created.locationPath

$dupCodeCheck = Call 'POST' '/equipments' $equip @{ name = "冒烟测试设备2$suffix"; categoryId = 1; locationId = $line.id }
Check '连续新增编码不重复' ($dupCodeCheck.Status -eq 200 -and $dupCodeCheck.Json.data.code -ne $created.code) "$($dupCodeCheck.Json.data.code)"

$secondId = $dupCodeCheck.Json.data.id
$updateEq = Call 'PUT' "/equipments/$($created.id)" $equip @{
    name = "冒烟测试设备$suffix-改"; categoryId = 1; locationId = $line.id; model = 'SMOKE-2'
}
Check '修改设备基础信息成功' ($updateEq.Status -eq 200 -and $updateEq.Json.data.name -like '*改') "status=$($updateEq.Status)"

$badLoc = Call 'POST' '/equipments' $equip @{ name = "非法位置设备$suffix"; categoryId = 1; locationId = 2 }
Check '设备不能挂到车间节点（只允许产线）' ($badLoc.Status -eq 400) "status=$($badLoc.Status)"

$badStatus = Call 'PUT' "/equipments/$($created.id)/status" $equip @{ targetStatus = 'MAINTENANCE' }
Check '禁止手工设置「维修中」状态' ($badStatus.Status -eq 400) "status=$($badStatus.Status)"

$stop = Call 'PUT' "/equipments/$($created.id)/status" $equip @{ targetStatus = 'STOPPED'; remark = '验收停用' }
Check '设备停用成功（RUNNING → STOPPED）' ($stop.Status -eq 200 -and $stop.Json.data.status -eq 'STOPPED') "status=$($stop.Status)"
$resume = Call 'PUT' "/equipments/$($created.id)/status" $equip @{ targetStatus = 'RUNNING' }
Check '停用设备可恢复运行（STOPPED → RUNNING）' ($resume.Status -eq 200 -and $resume.Json.data.status -eq 'RUNNING') "status=$($resume.Status)"
$scrap = Call 'PUT' "/equipments/$($created.id)/status" $equip @{ targetStatus = 'SCRAPPED'; remark = '验收报废' }
Check '设备报废成功（RUNNING → SCRAPPED）' ($scrap.Status -eq 200 -and $scrap.Json.data.status -eq 'SCRAPPED') "status=$($scrap.Status)"
$resumeScrap = Call 'PUT' "/equipments/$($created.id)/status" $equip @{ targetStatus = 'RUNNING' }
Check '报废设备不可恢复运行' ($resumeScrap.Status -eq 400) "status=$($resumeScrap.Status)"

$qr = Call 'GET' "/equipments/$($created.id)/qrcode" $equip $null
Check '二维码接口返回 PNG 图片流' ($qr.Status -eq 200 -and $qr.ContentType -like 'image/png*' -and $qr.Bytes -gt 500) "status=$($qr.Status) type=$($qr.ContentType) bytes=$($qr.Bytes)"

$scan = Call 'GET' "/equipments/scan?code=$($created.code)" $admin $null
Check '扫码接口按编码返回设备与活动工单字段' ($scan.Status -eq 200 -and $scan.Json.data.equipment.code -eq $created.code -and $scan.Json.data.PSObject.Properties.Name -contains 'activeOrder') "status=$($scan.Status)"
$scanMissing = Call 'GET' '/equipments/scan?code=EQ-NONE-9999' $admin $null
Check '扫码不存在的编码返回 404' ($scanMissing.Status -eq 404) "status=$($scanMissing.Status)"
Check '设备详情返回 activeOrder 字段（无工单时为 null）' (
    $scan.Json.data.equipment.PSObject.Properties.Name -contains 'activeOrder' -and $null -eq $scan.Json.data.equipment.activeOrder
) ''

$deleteEq = Call 'DELETE' "/equipments/$($secondId)" $equip $null
Check '删除设备成功（逻辑删除）' ($deleteEq.Status -eq 200) "status=$($deleteEq.Status)"
$afterDelete = Call 'GET' "/equipments/$($secondId)" $equip $null
Check '删除后详情返回 404' ($afterDelete.Status -eq 404) "status=$($afterDelete.Status)"

$deleteScrapped = Call 'DELETE' "/equipments/$($created.id)" $equip $null
Check '删除已报废设备成功（清理验收数据）' ($deleteScrapped.Status -eq 200) "status=$($deleteScrapped.Status)"

$deleteLine = Call 'DELETE' "/locations/$($line.id)" $equip $null
Check '产线仍有设备时删除被拒绝' ($deleteLine.Status -in 400, 409) "status=$($deleteLine.Status)"
$deleteRoot = Call 'DELETE' '/locations/1' $equip $null
Check '厂区仍有子节点时删除被拒绝' ($deleteRoot.Status -in 400, 409) "status=$($deleteRoot.Status)"

Write-Host "== 用户 / 车间 / 字典维护 ==" -ForegroundColor Cyan
$users = Call 'GET' '/system/users?pageNum=1&pageSize=20' $admin $null
Check '用户分页返回 7 个种子账号' ($users.Status -eq 200 -and $users.Json.data.total -ge 7) "total=$($users.Json.data.total)"
Check '用户列表不下发密码散列' (-not ($users.Json.data.list[0].PSObject.Properties.Name -contains 'passwordHash')) ''

$newUser = Call 'POST' '/system/users' $admin @{
    username = "smk$suffix"; realName = '冒烟用户'; role = 'TECHNICIAN'; deptId = 3; password = '123456'
}
Check '新增技术员成功' ($newUser.Status -eq 200 -and $newUser.Json.data.deptName) "status=$($newUser.Status) msg=$($newUser.Json.message)"
$dupUser = Call 'POST' '/system/users' $admin @{ username = "smk$suffix"; realName = '重复'; role = 'TECHNICIAN'; deptId = 3 }
Check '重复账号被拒绝（409）' ($dupUser.Status -eq 409) "status=$($dupUser.Status)"
$badRoleCombo = Call 'POST' '/system/users' $admin @{ username = "smk2$suffix"; realName = '错组合'; role = 'ADMIN'; deptId = 1 }
Check 'ADMIN 带车间被拒绝（角色-车间组合校验）' ($badRoleCombo.Status -eq 400) "status=$($badRoleCombo.Status)"
$techNoDept = Call 'POST' '/system/users' $admin @{ username = "smk3$suffix"; realName = '无车间'; role = 'TECHNICIAN' }
Check '技术员缺车间被拒绝' ($techNoDept.Status -eq 400) "status=$($techNoDept.Status)"

$userId = $newUser.Json.data.id
$updateUser = Call 'PUT' "/system/users/$userId" $admin @{ realName = '冒烟用户-改'; role = 'TECHNICIAN'; deptId = 3 }
Check '修改用户成功' ($updateUser.Status -eq 200 -and $updateUser.Json.data.realName -like '*改') "status=$($updateUser.Status)"
$disable = Call 'PUT' "/system/users/$userId/status" $admin @{ status = 0 }
Check '停用用户成功' ($disable.Status -eq 200) "status=$($disable.Status)"
$disabledLogin = Call 'POST' '/auth/login' $null @{ username = "smk$suffix"; password = '123456' }
Check '停用账号无法登录' ($disabledLogin.Status -eq 401) "status=$($disabledLogin.Status)"
$selfDisable = Call 'PUT' '/system/users/1/status' $admin @{ status = 0 }
Check '不能停用自己' ($selfDisable.Status -in 400, 409) "status=$($selfDisable.Status)"

$reset = Call 'PUT' "/system/users/$userId/reset-password" $admin $null
Check '重置密码成功' ($reset.Status -eq 200) "status=$($reset.Status)"
$deleteUser = Call 'DELETE' "/system/users/$userId" $admin $null
Check '删除用户成功' ($deleteUser.Status -eq 200) "status=$($deleteUser.Status)"
$selfDelete = Call 'DELETE' '/system/users/1' $admin $null
Check '不能删除自己' ($selfDelete.Status -in 400, 409) "status=$($selfDelete.Status)"

$dept = Call 'POST' '/system/departments' $admin @{ name = "临时车间$suffix"; code = "T$suffix"; sortOrder = 99; status = 1 }
Check '新增车间成功' ($dept.Status -eq 200) "status=$($dept.Status) msg=$($dept.Json.message)"
$dupDept = Call 'POST' '/system/departments' $admin @{ name = '重复'; code = "T$suffix"; sortOrder = 98; status = 1 }
Check '重复车间编码被拒绝（409）' ($dupDept.Status -eq 409) "status=$($dupDept.Status)"
if ($dept.Status -eq 200) {
    $renameDept = Call 'PUT' "/system/departments/$($dept.Json.data.id)" $admin @{ name = "临时车间$suffix-改"; code = "T$suffix"; sortOrder = 99; status = 1 }
    Check '修改车间名称成功且编码不可变' ($renameDept.Status -eq 200 -and $renameDept.Json.data.name -like '*改') "status=$($renameDept.Status)"
    $delDept = Call 'DELETE' "/system/departments/$($dept.Json.data.id)" $admin $null
    Check '删除空车间成功' ($delDept.Status -eq 200) "status=$($delDept.Status)"
}
$delDeptInUse = Call 'DELETE' '/system/departments/1' $admin $null
Check '车间仍有用户/设备时删除被拒绝' ($delDeptInUse.Status -in 400, 409) "status=$($delDeptInUse.Status)"

$dict = Call 'POST' '/system/dicts' $admin @{
    typeCode = 'SMOKE_TYPE'; typeName = '验收字典'; itemCode = "K$suffix"; itemLabel = "验收项$suffix"; sortOrder = 1; status = 1; remark = 'smoke'
}
Check '新增字典项成功' ($dict.Status -eq 200) "status=$($dict.Status) msg=$($dict.Json.message)"
$dictList = Call 'GET' '/meta/dicts?typeCode=SMOKE_TYPE' $admin $null
Check '/api/meta/dicts 可按类型过滤并返回新增项' ($dictList.Status -eq 200 -and ($dictList.Json.data | Where-Object { $_.itemCode -eq "K$suffix" })) ''
if ($dict.Status -eq 200) {
    $dictUpd = Call 'PUT' "/system/dicts/$($dict.Json.data.id)" $admin @{
        typeCode = 'SMOKE_TYPE'; typeName = '验收字典'; itemCode = "K$suffix"; itemLabel = "验收项$suffix-改"; sortOrder = 2; status = 0
    }
    Check '修改字典项成功' ($dictUpd.Status -eq 200 -and $dictUpd.Json.data.status -eq 0) "status=$($dictUpd.Status)"
    $dictDel = Call 'DELETE' "/system/dicts/$($dict.Json.data.id)" $admin $null
    Check '删除字典项成功' ($dictDel.Status -eq 200) "status=$($dictDel.Status)"
}

Write-Host "== 元数据接口 ==" -ForegroundColor Cyan
$enums = Call 'GET' '/meta/enums' $tech01 $null
$groups = @('role', 'workOrderStatus', 'equipmentStatus', 'priority', 'orderType', 'requestStatus', 'supplementStatus', 'locationLevel', 'stockChangeType', 'workOrderAction')
$missing = @($groups | Where-Object { $enums.Json.data.PSObject.Properties.Name -notcontains $_ })
Check '枚举下发包含全部 10 组' ($enums.Status -eq 200 -and $missing.Count -eq 0) ($missing -join ',')
$techs = Call 'GET' '/meta/technicians' $equip $null
Check '技术员下拉返回 2 名启用技术员' ($techs.Status -eq 200 -and $techs.Json.data.Count -eq 2) "count=$($techs.Json.data.Count)"
$supers = Call 'GET' '/meta/supervisors?deptId=1' $equip $null
Check '主管下拉按车间过滤' ($supers.Status -eq 200 -and $supers.Json.data.Count -ge 1) "count=$($supers.Json.data.Count)"

$pubEnums = Call 'GET' '/meta/enums' $null $null
Check '枚举接口免登录可读（《03》公开）' ($pubEnums.Status -eq 200) "status=$($pubEnums.Status)"
$pubDicts = Call 'GET' '/meta/dicts' $null $null
$faultCount = @($pubDicts.Json.data | Where-Object { $_.typeCode -eq 'fault_type' }).Count
Check '字典接口免登录可读且含预置故障类型' ($pubDicts.Status -eq 200 -and $faultCount -eq 4) "status=$($pubDicts.Status) faultCount=$faultCount"
$filteredDicts = Call 'GET' '/meta/dicts?typeCode=part_unit' $null $null
Check '字典按 typeCode 过滤' ($filteredDicts.Status -eq 200 -and $filteredDicts.Json.data.Count -eq 4 -and
    @($filteredDicts.Json.data | Where-Object { $_.typeCode -ne 'part_unit' }).Count -eq 0) "count=$($filteredDicts.Json.data.Count)"

Write-Host ''
$total = $script:pass + $script:fail
Write-Host "==== M1 验收结果：$($script:pass)/$total 通过，失败 $($script:fail) ====" -ForegroundColor $(if ($script:fail -eq 0) { 'Green' } else { 'Red' })
if ($script:fail -gt 0) { exit 1 }
