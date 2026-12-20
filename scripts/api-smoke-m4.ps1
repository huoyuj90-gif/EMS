# =====================================================================
# EMS M4 验收脚本：AC-16 ~ AC-19（M0~M3 由各自脚本回归）
#   AC-16 设备锁一致性巡检：终态占锁 / 活动缺锁 / 设备状态不符 → 修复 + WARN，且不改工单状态
#   AC-17 缺件汇总：昨日 SHORTAGE 去重，只发一条 SHORTAGE_MARKED
#   AC-18 统计口径：故障/工作量/备件与 SQL 手工复核一致；改动停机 → MTBF 变化；0 故障 → null
#   AC-19 部署物料与 OpenAPI：deploy/ 五个文件、/v3/api-docs 四个统计路径
# 用法：pwsh -NoProfile -File scripts\api-smoke-m4.ps1
# 前置：后端 8080 已启动（M4 版本），MySQL 3306 可连；脚本自带清场与造数
# =====================================================================
$ErrorActionPreference = 'Stop'
$Base = 'http://127.0.0.1:8080/api'
$Root = Split-Path -Parent $PSScriptRoot
$Mysql = 'C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe'
$pass = 0; $fail = 0; $failDetail = @()

function Check($name, $cond, $extra = '') {
    if ($cond) { $script:pass++; Write-Host ("  [PASS] " + $name) }
    else { $script:fail++; $script:failDetail += $name; Write-Host ("  [FAIL] " + $name + " " + $extra) -ForegroundColor Red }
}

function Sql($q) {
    $out = & $Mysql --user=root --password=123456 --host=127.0.0.1 --port=3306 --protocol=TCP --database=ems -N -B -e $q 2>$null
    return ($out | Out-String).Trim()
}

function Login($u, $p = '123456') {
    $r = Invoke-RestMethod -Uri "$Base/auth/login" -Method Post -ContentType 'application/json' -Body (@{ username = $u; password = $p } | ConvertTo-Json)
    if ($r.code -ne 0) { throw "登录失败：$u" }
    return $r.data.token
}

function Api($method, $path, $token, $body = $null) {
    $h = @{ Authorization = "Bearer $token" }
    $req = @{ Uri = "$Base$path"; Method = $method; Headers = $h; SkipHttpErrorCheck = $true }
    if ($body -ne $null) { $req.ContentType = 'application/json'; $req.Body = ($body | ConvertTo-Json -Depth 6 -Compress) }
    $resp = Invoke-WebRequest @req
    $parsed = $null
    try { $parsed = $resp.Content | ConvertFrom-Json } catch { }
    return [pscustomobject]@{ Status = [int]$resp.StatusCode; Code = $(if ($parsed) { $parsed.code } else { $null }); Msg = $(if ($parsed) { $parsed.message } else { '' }); Data = $(if ($parsed) { $parsed.data } else { $null }); Raw = $resp.Content }
}

function Num($v) { if ($v -eq $null -or "$v" -eq '') { return $null } return [decimal]$v }
function Null($v) { return ($null -eq $v) }

$TA = Login 'admin'
$TEquip = Login 'equip'
$T1 = Login 'tech01'
$TOp1 = Login 'op01'

$U = @{ admin = 1; equip = 2; tech01 = 3; tech02 = 4; op01 = 5; sup01 = 6; op02 = 7 }

# ---------------------------------------------------------------------------
# 造数：一张工单 = rp_request + rp_work_order
# ---------------------------------------------------------------------------
function NewOrder($eqId, $deptId, $techId, $day, $assigned, $accepted, $completed, $closed,
                  $downtime, $type, $status, $shortage, $workHours, $downFlag) {
    $rno = "REQ$($day.Replace('-',''))$((Get-Random -Minimum 1000 -Maximum 9999))"
    $ono = "WO$($day.Replace('-',''))$((Get-Random -Minimum 1000 -Maximum 9999))"
    $isDown = if ($downFlag -eq $null) { if ($downtime -gt 0) { 1 } else { 0 } } else { $downFlag }
    $tCols = @()
    $tVals = @()
    $map = @{ assigned_at = $assigned; accepted_at = $accepted; completed_at = $completed; closed_at = $closed }
    foreach ($k in $map.Keys) {
        if ($map[$k]) { $tCols += $k; $tVals += "'$($day) $($map[$k])'" } else { $tCols += $k; $tVals += 'NULL' }
    }
    Sql ("INSERT INTO rp_request(request_no,equipment_id,dept_id,reporter_id,fault_desc,priority,is_downtime,downtime_start,status,created_at,updated_at) " +
        "VALUES('$rno',$eqId,$deptId,$($U.op01),'M4 验收造数','NORMAL',$isDown," + $(if ($isDown -eq 1) { "'$day 07:30:00'" } else { 'NULL' }) + ",'SUBMITTED','$day 07:30:00','$day 07:30:00')") | Out-Null
    $reqId = Sql 'SELECT MAX(id) FROM rp_request'
    Sql ("INSERT INTO rp_work_order(order_no,order_type,request_id,equipment_id,dept_id,assignee_id,status,priority," +
        ($tCols -join ',') + ",downtime_minutes,reject_count,shortage_flag,work_hours,equipment_restored,version,created_at,updated_at) VALUES(" +
        "'$ono','$type',$reqId,$eqId,$deptId," + $(if ($techId) { $techId } else { 'NULL' }) + ",'$status','NORMAL'," +
        ($tVals -join ',') + ",$downtime,0,$shortage," + $(if ($workHours -ne $null) { $workHours } else { 'NULL' }) + ",1,0,'$day 07:30:00','$day 07:30:00')") | Out-Null
    return Sql 'SELECT MAX(id) FROM rp_work_order'
}

# ---------------------------------------------------------------------------
Write-Host "`n=== 0. 清场与造数 ==="
Sql "DELETE FROM sp_usage; DELETE FROM sp_stock_log; DELETE FROM sp_part; DELETE FROM rp_work_order_log; DELETE FROM rp_supplement; DELETE FROM rp_work_order; DELETE FROM rp_equipment_lock; DELETE FROM rp_request; DELETE FROM nt_message; DELETE FROM sch_dispatch_cursor;" | Out-Null
Sql "UPDATE eq_equipment SET status='RUNNING', manual_maintenance=0 WHERE deleted=0; UPDATE eq_equipment SET status='STOPPED' WHERE id=3;" | Out-Null
Check '清场：业务表清空' ((Sql 'SELECT COUNT(*) FROM rp_work_order') -eq '0' -and (Sql 'SELECT COUNT(*) FROM rp_equipment_lock') -eq '0')
Check '造数前设备 12 台可选' ((Sql 'SELECT COUNT(*) FROM eq_equipment WHERE deleted=0') -eq '12')

# 3 张已关闭故障工单（统计期内）+ 1 张 PM + 1 张已取消 + 1 张期外
$woA = NewOrder 1 1 $U.tech01 '2026-12-10' '08:00:00' '08:20:00' '09:20:00' '09:40:00' 60 'FAULT' 'CLOSED' 0 1.0 $null
$woB = NewOrder 1 1 $U.tech01 '2026-12-11' '10:00:00' '10:30:00' '12:30:00' '12:50:00' 120 'FAULT' 'CLOSED' 0 2.0 $null
$woC = NewOrder 2 1 $U.tech02 '2026-12-12' '11:00:00' '11:10:00' '11:40:00' '12:00:00' 0 'FAULT' 'CLOSED' 0 0.5 $null
$woPm = NewOrder 4 1 $U.tech01 '2026-12-09' '08:00:00' '08:10:00' '10:00:00' '10:20:00' 0 'PM' 'CLOSED' 0 2.0 $null
$woCancel = NewOrder 5 1 $U.tech02 '2026-12-08' '09:00:00' $null $null $null 0 'FAULT' 'CANCELLED' 0 $null 1
$woOut = NewOrder 6 1 $U.tech01 '2026-01-05' '08:00:00' '08:30:00' '10:30:00' '11:00:00' 120 'FAULT' 'CLOSED' 0 2.0 $null
Check '造数：6 张工单落库' ((Sql 'SELECT COUNT(*) FROM rp_work_order') -eq '6')

# ---------------------------------------------------------------------------
Write-Host "`n=== 1. AC-18 故障统计口径 ==="
$f = Api GET '/stat/fault?startDate=2026-12-01&endDate=2026-12-31' $TEquip
Check 'AC-18 故障统计接口可用' ($f.Code -eq 0) $f.Raw
$s = $f.Data.summary
$sqlFault = [int](Sql "SELECT COUNT(*) FROM rp_work_order WHERE order_type='FAULT' AND status='CLOSED' AND closed_at>='2026-12-01' AND closed_at<'2027-01-01'")
$sqlDown = [int](Sql "SELECT COALESCE(SUM(downtime_minutes),0) FROM rp_work_order WHERE order_type='FAULT' AND status='CLOSED' AND closed_at>='2026-12-01' AND closed_at<'2027-01-01'")
$sqlMttr = Sql "SELECT ROUND(SUM(TIMESTAMPDIFF(SECOND,accepted_at,completed_at))/3600/COUNT(*),1) FROM rp_work_order WHERE order_type='FAULT' AND status='CLOSED' AND closed_at>='2026-12-01' AND closed_at<'2027-01-01'"
$sqlResp = Sql "SELECT ROUND(SUM(TIMESTAMPDIFF(SECOND,assigned_at,accepted_at))/3600/COUNT(*),1) FROM rp_work_order WHERE order_type='FAULT' AND status='CLOSED' AND closed_at>='2026-12-01' AND closed_at<'2027-01-01'"
$periodHours = 31 * 24
$sqlMtbf = [math]::Round((12 * $periodHours * 60 - $sqlDown) / 60 / $sqlFault, 1)
Check 'AC-18 故障次数=3（PM/取消/期外均不计）' ([int]$s.faultCount -eq 3 -and $sqlFault -eq 3) "api=$($s.faultCount) sql=$sqlFault"
Check 'AC-18 设备台数=12' ([int]$s.equipmentCount -eq 12) $f.Raw
Check 'AC-18 故障率=0.25（3/12）' ((Num $s.faultRate) -eq 0.25) "api=$($s.faultRate)"
Check 'AC-18 累计停机=180 分钟' ([int]$s.totalDowntimeMinutes -eq 180 -and $sqlDown -eq 180) "api=$($s.totalDowntimeMinutes)"
Check 'AC-18 MTTR=1.2 小时（与 SQL 复核一致）' ((Num $s.mttrHours) -eq (Num $sqlMttr)) "api=$($s.mttrHours) sql=$sqlMttr"
Check 'AC-18 响应时长=0.3 小时（与 SQL 复核一致）' ((Num $s.responseHours) -eq (Num $sqlResp)) "api=$($s.responseHours) sql=$sqlResp"
Check 'AC-18 MTBF=2975.0 小时（12×744−3）/3' ((Num $s.mtbfHours) -eq (Num $sqlMtbf)) "api=$($s.mtbfHours) sql=$sqlMtbf"

# 改停机 → MTBF 变化
Sql "UPDATE rp_work_order SET downtime_minutes=120 WHERE id=$woA" | Out-Null
$f2 = Api GET '/stat/fault?startDate=2026-12-01&endDate=2026-12-31' $TEquip
Check 'AC-18 停机 60→120 后累计停机=240' ([int]$f2.Data.summary.totalDowntimeMinutes -eq 240) $f2.Raw
Check 'AC-18 停机变化后 MTBF 随之下降（2974.7）' ((Num $f2.Data.summary.mtbfHours) -lt (Num $s.mtbfHours) -and (Num $f2.Data.summary.mtbfHours) -eq 2974.7) "api=$($f2.Data.summary.mtbfHours)"
Sql "UPDATE rp_work_order SET downtime_minutes=60 WHERE id=$woA" | Out-Null

# 0 故障 → null
$f0 = Api GET '/stat/fault?startDate=2026-06-01&endDate=2026-06-02' $TEquip
Check 'AC-18 空期故障次数=0' ([int]$f0.Data.summary.faultCount -eq 0) $f0.Raw
Check 'AC-18 空期 MTBF/MTTR/响应时长均为 null（前端显示 —）' ((Null $f0.Data.summary.mtbfHours) -and (Null $f0.Data.summary.mttrHours) -and (Null $f0.Data.summary.responseHours)) $f0.Raw
Check 'AC-18 空期仍返回设备台数 12' ([int]$f0.Data.summary.equipmentCount -eq 12) $f0.Raw

# 维度与筛选
$cat = Api GET '/stat/fault?startDate=2026-12-01&endDate=2026-12-31&dimension=CATEGORY' $TEquip
$cnc = @($cat.Data.rows | Where-Object { $_.dimensionCode -eq 'CNC' })[0]
$assy = @($cat.Data.rows | Where-Object { $_.dimensionCode -eq 'ASSY' })[0]
Check 'AC-18 分类维度：CNC 故障 3 / 台数 4 / 故障率 0.75' ([int]$cnc.faultCount -eq 3 -and (Num $cnc.faultRate) -eq 0.75) ($cnc | ConvertTo-Json -Compress)
Check 'AC-18 分类维度：ASSY 0 故障 → MTBF 为 null' ([int]$assy.faultCount -eq 0 -and (Null $assy.mtbfHours)) ($assy | ConvertTo-Json -Compress)
$dep = Api GET '/stat/fault?startDate=2026-12-01&endDate=2026-12-31&dimension=DEPT' $TEquip
Check 'AC-18 车间维度只返回有设备的车间' (@($dep.Data.rows | Where-Object { $_.dimensionCode -eq 'D09' }).Count -eq 0) ($dep.Data.rows | ConvertTo-Json -Compress)
$d2 = Api GET '/stat/fault?startDate=2026-12-01&endDate=2026-12-31&deptId=2' $TEquip
Check 'AC-18 deptId=2 过滤后 0 故障、台数 4、MTBF null' ([int]$d2.Data.summary.faultCount -eq 0 -and [int]$d2.Data.summary.equipmentCount -eq 4 -and (Null $d2.Data.summary.mtbfHours)) $d2.Raw
$bad = Api GET '/stat/fault?startDate=2026-12-01&endDate=2026-12-31&dimension=WRONG' $TEquip
Check 'AC-18 非法 dimension 返回 400' ($bad.Status -eq 400) $bad.Raw

# ---------------------------------------------------------------------------
Write-Host "`n=== 2. AC-18 人员工作量 ==="
$w = Api GET '/stat/workload?startDate=2026-12-01&endDate=2026-12-31' $TEquip
Check 'AC-18 工作量接口可用' ($w.Code -eq 0) $w.Raw
$rowTech1 = @($w.Data | Where-Object { $_.userId -eq $U.tech01 })[0]
$rowTech2 = @($w.Data | Where-Object { $_.userId -eq $U.tech02 })[0]
Check 'AC-18 李维修接单 3 / 完成 3 / 关闭 3（含 PM，期外单不计）' ([int]$rowTech1.acceptedCount -eq 3 -and [int]$rowTech1.completedCount -eq 3 -and [int]$rowTech1.closedCount -eq 3) ($rowTech1 | ConvertTo-Json -Compress)
Check 'AC-18 李维修工时 5.0 小时（1.0+2.0+2.0）' ((Num $rowTech1.workHours) -eq 5.0) "workHours=$($rowTech1.workHours)"
Check 'AC-18 赵维修接单 2 / 完成 1 / 工时 0.5（取消单不完成、不计工时）' ([int]$rowTech2.acceptedCount -eq 2 -and [int]$rowTech2.completedCount -eq 1 -and (Num $rowTech2.workHours) -eq 0.5) ($rowTech2 | ConvertTo-Json -Compress)

$selfW = Api GET '/stat/workload?startDate=2026-12-01&endDate=2026-12-31' $T1
Check 'AC-18 技术员只能看本人工作量（仅 1 行且为本人）' (@($selfW.Data).Count -le 1 -and (@($selfW.Data | Where-Object { $_.userId -ne $U.tech01 }).Count -eq 0)) $selfW.Raw
$forbidFault = Api GET '/stat/fault?startDate=2026-12-01&endDate=2026-12-31' $T1
Check 'AC-18 技术员访问故障统计 403' ($forbidFault.Status -eq 403) $forbidFault.Raw

# ---------------------------------------------------------------------------
Write-Host "`n=== 3. AC-18 备件消耗 ==="
$p1 = Api POST '/parts' $TEquip @{ name = 'M4 验收轴承'; spec = '6205'; unit = '个'; price = 50.00; stockQty = 20; safetyStock = 5 }
Check 'AC-18 新建备件成功' ($p1.Code -eq 0) $p1.Raw
$partId = $p1.Data.id
Sql "INSERT INTO sp_usage(work_order_id,part_id,quantity,unit_price,amount,used_by,used_at,created_at) VALUES($woA,$partId,2,50.00,100.00,$($U.tech01),'2026-12-10 09:20:00','2026-12-10 09:20:00')" | Out-Null
Sql "INSERT INTO sp_usage(work_order_id,part_id,quantity,unit_price,amount,used_by,used_at,created_at) VALUES($woB,$partId,1,50.00,50.00,$($U.tech01),'2026-12-11 12:30:00','2026-12-11 12:30:00')" | Out-Null
Sql "UPDATE rp_work_order SET shortage_flag=1 WHERE id=$woC" | Out-Null
$pt = Api GET '/stat/parts?startDate=2026-12-01&endDate=2026-12-31' $TEquip
Check 'AC-18 备件接口可用' ($pt.Code -eq 0) $pt.Raw
Check 'AC-18 备件消耗数量合计 3' ([int]$pt.Data.summary.totalQuantity -eq 3) $pt.Raw
Check 'AC-18 备件消耗金额合计 150.00（不含人工）' ((Num $pt.Data.summary.totalAmount) -eq 150.00) $pt.Raw
Check 'AC-18 缺件工单数 1（shortage_flag=1 且 CLOSED）' ([int]$pt.Data.summary.shortageOrderCount -eq 1) $pt.Raw
$row = @($pt.Data.rows | Where-Object { $_.partId -eq $partId })[0]
Check 'AC-18 备件行数量 3 / 金额 150.00' ([int]$row.quantity -eq 3 -and (Num $row.amount) -eq 150.00) ($row | ConvertTo-Json -Compress)

$ov = Api GET '/stat/overview' $TEquip
Check 'AC-18 概览接口可用且设备总数 12' ($ov.Code -eq 0 -and [int]$ov.Data.equipmentTotal -eq 12) $ov.Raw
Check 'AC-18 概览：近 30 天故障次数 ≥3' ([int]$ov.Data.faultCount30d -ge 3) $ov.Raw

# ---------------------------------------------------------------------------
Write-Host "`n=== 4. AC-16 设备锁一致性巡检 ==="
# 4.1 终态工单仍占锁 + 设备 9 有活动停机工单却显示 RUNNING
$woActive = NewOrder 9 2 $U.tech02 '2026-12-19' '09:00:00' '09:30:00' $null $null 0 'FAULT' 'IN_PROGRESS' 0 $null 1
Sql "INSERT INTO rp_equipment_lock(equipment_id,work_order_id,locked_at,locked_by) VALUES(1,$woA,NOW(),1)" | Out-Null
Sql "UPDATE eq_equipment SET status='RUNNING' WHERE id=9" | Out-Null
Check 'AC-16 已造：终态工单占锁 + 设备 9 状态不符' ((Sql 'SELECT COUNT(*) FROM rp_equipment_lock WHERE equipment_id=1') -eq '1' -and (Sql 'SELECT status FROM eq_equipment WHERE id=9') -eq 'RUNNING')
$job1 = Api POST '/admin/jobs/lock-consistency' $TA
Check 'AC-16 巡检接口可用' ($job1.Code -eq 0) $job1.Raw
Check 'AC-16 检出并清理 1 条终态占锁' ([int]$job1.Data.redundantLocks -eq 1) $job1.Raw
Check 'AC-16 锁已删除（equipment=1）' ((Sql 'SELECT COUNT(*) FROM rp_equipment_lock WHERE equipment_id=1') -eq '0')
Check 'AC-16 设备 9 状态被修正为 MAINTENANCE' ((Sql 'SELECT status FROM eq_equipment WHERE id=9') -eq 'MAINTENANCE')
Check 'AC-16 巡检不改工单状态（WO-A 仍 CLOSED、活动单仍 IN_PROGRESS）' ((Sql "SELECT status FROM rp_work_order WHERE id=$woA") -eq 'CLOSED' -and (Sql "SELECT status FROM rp_work_order WHERE id=$woActive") -eq 'IN_PROGRESS')

# 4.2 活动工单缺锁
Sql 'DELETE FROM rp_equipment_lock WHERE equipment_id=9' | Out-Null
$job2 = Api POST '/admin/jobs/lock-consistency' $TA
Check 'AC-16 检出并补齐 1 条缺失锁' ([int]$job2.Data.missingLocks -eq 1) $job2.Raw
Check 'AC-16 锁已补回（equipment=9）' ((Sql 'SELECT work_order_id FROM rp_equipment_lock WHERE equipment_id=9') -eq "$woActive")

# 4.3 幂等
$job3 = Api POST '/admin/jobs/lock-consistency' $TA
Check 'AC-16 再巡检全为 0（幂等）' ([int]$job3.Data.redundantLocks -eq 0 -and [int]$job3.Data.missingLocks -eq 0 -and [int]$job3.Data.statusMismatches -eq 0) $job3.Raw
$logHit = $false
if (Test-Path "$Root\target-run.log") {
    $logHit = (Select-String -Path "$Root\target-run.log" -Pattern 'WARN.*\[lock-check\]' -SimpleMatch:$false | Measure-Object).Count -gt 0
}
Check 'AC-16 WARN 告警日志已输出 lock-check' $logHit

# ---------------------------------------------------------------------------
Write-Host "`n=== 5. AC-17 缺件汇总 ==="
Sql "INSERT INTO rp_work_order_log(work_order_id,action,from_status,to_status,operator_id,remark,created_at) VALUES($woA,'SHORTAGE','IN_PROGRESS','IN_PROGRESS',$($U.tech01),'缺件等货',CONCAT(CURDATE() - INTERVAL 1 DAY,' 14:00:00'))" | Out-Null
Sql "INSERT INTO rp_work_order_log(work_order_id,action,from_status,to_status,operator_id,remark,created_at) VALUES($woB,'SHORTAGE','IN_PROGRESS','IN_PROGRESS',$($U.tech01),'缺件等货',CONCAT(CURDATE() - INTERVAL 1 DAY,' 15:00:00'))" | Out-Null
Sql "INSERT INTO rp_work_order_log(work_order_id,action,from_status,to_status,operator_id,remark,created_at) VALUES($woA,'SHORTAGE','IN_PROGRESS','IN_PROGRESS',$($U.tech01),'同单重复登记',CONCAT(CURDATE() - INTERVAL 1 DAY,' 16:00:00'))" | Out-Null
$sj = Api POST '/admin/jobs/shortage-summary' $TA
Check 'AC-17 汇总接口可用' ($sj.Code -eq 0) $sj.Raw
Check 'AC-17 昨日缺件去重后 2 张工单' ([int]$sj.Data.orderCount -eq 2) $sj.Raw
Check 'AC-17 已发送汇总' ($sj.Data.sent -eq $true) $sj.Raw
Check 'AC-17 只发一条 SHORTAGE_MARKED' ((Sql "SELECT COUNT(*) FROM nt_message WHERE msg_type='SHORTAGE_MARKED'") -eq '1')
Check 'AC-17 汇总消息发给设备管理员（receiver=2）' ((Sql "SELECT COUNT(*) FROM nt_message WHERE msg_type='SHORTAGE_MARKED' AND receiver_id=2") -eq '1')
$sj2 = Api POST '/admin/jobs/shortage-summary' $TA
Check 'AC-17 同日重复触发不再发信' ($sj2.Data.sent -eq $false -and (Sql "SELECT COUNT(*) FROM nt_message WHERE msg_type='SHORTAGE_MARKED'") -eq '1') $sj2.Raw

# ---------------------------------------------------------------------------
Write-Host "`n=== 6. T52 补充报修超时巡检（30 分钟 / SUPPLEMENT_TIMEOUT）==="
Sql ("INSERT INTO rp_supplement(supplement_no,request_id,work_order_id,equipment_id,dept_id,applicant_id,supplement_desc,status,created_at,updated_at) " +
    "SELECT 'BC-M4-TIMEOUT',(SELECT request_id FROM rp_work_order WHERE id=$woA),$woA,1,1,$($U.tech01),'M4 超时验收','PENDING_APPROVAL',NOW() - INTERVAL 5 HOUR,NOW() - INTERVAL 5 HOUR") | Out-Null
$sn = Api POST '/supplements/timeout-notify' $TA
Check 'T52 超时巡检接口可用' ($sn.Code -eq 0) $sn.Raw
Check 'T52 发出 1 条超时提醒' ([int]$sn.Data -eq 1) $sn.Raw
Check 'T52 msg_type=SUPPLEMENT_TIMEOUT 给主管与设备管理员各 1 条' ((Sql "SELECT COUNT(*) FROM nt_message WHERE msg_type='SUPPLEMENT_TIMEOUT'") -eq '2' -and (Sql "SELECT COUNT(*) FROM nt_message WHERE msg_type='SUPPLEMENT_TIMEOUT' AND receiver_id IN (6,2)") -eq '2')
Check 'T52 notified_proxy_at 已回写（不重复提醒）' ((Sql "SELECT notified_proxy_at IS NOT NULL FROM rp_supplement WHERE supplement_no='BC-M4-TIMEOUT'") -eq '1')
$sn2 = Api POST '/supplements/timeout-notify' $TA
Check 'T52 再次巡检不再重复提醒' ([int]$sn2.Data -eq 0 -and (Sql "SELECT COUNT(*) FROM nt_message WHERE msg_type='SUPPLEMENT_TIMEOUT'") -eq '2') $sn2.Raw

# ---------------------------------------------------------------------------
Write-Host "`n=== 7. AC-19 部署物料与 OpenAPI ==="
foreach ($f in @('deploy\nginx-ems.conf', 'deploy\ems.service', 'deploy\ems.env.example', 'deploy\init-db.sh', 'deploy\deploy.sh')) {
    Check ("AC-19 部署文件存在：" + $f) (Test-Path (Join-Path $Root $f))
}
Check 'AC-19 部署文档存在：docs\部署文档.md' (Test-Path (Join-Path $Root 'docs\部署文档.md'))
$svc = Get-Content (Join-Path $Root 'deploy\ems.service') -Raw
Check 'AC-19 systemd 单元含 Restart=always 与 prod profile' ($svc -match 'Restart=always' -and $svc -match 'spring.profiles.active=prod')
$ng = Get-Content (Join-Path $Root 'deploy\nginx-ems.conf') -Raw
Check 'AC-19 Nginx 含 history 回退与 /api 反代、上传目录' ($ng -match 'try_files \$uri \$uri/ /index.html' -and $ng -match 'proxy_pass\s+http://127.0.0.1:8080' -and $ng -match 'alias /data/ems/uploads/')
$ini = Get-Content (Join-Path $Root 'deploy\init-db.sh') -Raw
Check 'AC-19 初始化脚本导入 schema.sql 并建应用账号' ($ini -match 'schema.sql' -and $ini -match 'CREATE USER IF NOT EXISTS')
$ovUpload = Get-Content (Join-Path $Root 'ems-application\src\main\resources\application-prod.yml') -Raw
Check 'AC-19 prod 上传目录走环境变量 EMS_UPLOAD_DIR' ($ovUpload -match 'EMS_UPLOAD_DIR')

try {
    $doc = Invoke-RestMethod -Uri 'http://127.0.0.1:8080/v3/api-docs' -TimeoutSec 10
    $paths = $doc.paths.PSObject.Properties.Name
    foreach ($p in @('/api/stat/overview', '/api/stat/fault', '/api/stat/workload', '/api/stat/parts', '/api/admin/jobs/lock-consistency', '/api/admin/jobs/shortage-summary', '/api/supplements/timeout-notify')) {
        Check ("AC-19 OpenAPI 已登记 " + $p) ($paths -contains $p)
    }
} catch {
    Check 'AC-19 OpenAPI 可访问' $false $_.Exception.Message
}

# ---------------------------------------------------------------------------
Write-Host "`n====================================================="
Write-Host ("M4 验收结果：PASS {0} / FAIL {1}" -f $pass, $fail) -ForegroundColor $(if ($fail -eq 0) { 'Green' } else { 'Red' })
if ($fail -gt 0) { $failDetail | ForEach-Object { Write-Host ("  - " + $_) -ForegroundColor Red }; exit 1 }
