# =====================================================================
# EMS M3 验收脚本：AC-09 ~ AC-15
#   AC-09 备件台账 / 库存调整 / 流水 / 领用扣减 / 库存不足 / 缺件标记
#   AC-10 报完成（原因、措施、工时、停机恢复时间校验；停机时长；主管通知）
#   AC-11 主管确认与驳回（锁释放、设备恢复、驳回计数、缺件关闭）
#   AC-14 补充报修（不建工单/不占锁、同意/拒绝、自审拦截、代行、关闭失效）
#   AC-15 设备状态联动矩阵
# 用法：pwsh -NoProfile -File scripts\api-smoke-m3.ps1
# 前置：后端 8080 已启动，MySQL 3306 可连；脚本自带清场（sp_* / rp_* / nt_message / 游标 / 本周排班）
# =====================================================================
$ErrorActionPreference = 'Stop'
$Base = 'http://127.0.0.1:8080/api'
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

$TA = Login 'admin'
$TEquip = Login 'equip'
$T1 = Login 'tech01'
$T2 = Login 'tech02'
$TOp1 = Login 'op01'
$TSup = Login 'sup01'
$TOp2 = Login 'op02'

$U = @{ admin = 1; equip = 2; tech01 = 3; tech02 = 4; op01 = 5; sup01 = 6; op02 = 7 }
$today = (Get-Date).ToString('yyyy-MM-dd')
$weekEnd = (Get-Date).AddDays(6).ToString('yyyy-MM-dd')
$nowStr = { (Get-Date).ToString('yyyy-MM-dd HH:mm:ss') }

# 工具：提交报修 → 强制派给 tech01 → 接单
function ForceOrder($eqId, $desc, $down) {
    $r = Api POST '/repairs' $TOp1 @{ equipmentId = $eqId; faultDesc = $desc; priority = 'NORMAL'; isDowntime = $down }
    if ($r.Code -ne 0) { throw "报修失败：$($r.Raw)" }
    $wo = $r.Data.workOrderId
    if ((Sql "SELECT assignee_id FROM rp_work_order WHERE id=$wo") -ne "$($U.tech01)") {
        Api POST "/work-orders/$wo/reassign" $TEquip @{ assigneeId = $U.tech01 } | Out-Null
    }
    Api POST "/work-orders/$wo/accept" $T1 | Out-Null
    return $r
}

# ---------- 0. 清场 ----------
Write-Host "`n=== 0. 清场 ==="
Sql "DELETE FROM sp_usage; DELETE FROM sp_stock_log; DELETE FROM sp_part; DELETE FROM rp_work_order_log; DELETE FROM rp_supplement; DELETE FROM rp_work_order; DELETE FROM rp_equipment_lock; DELETE FROM rp_request; DELETE FROM sch_dispatch_cursor; DELETE FROM nt_message;" | Out-Null
Sql "UPDATE eq_equipment SET status='RUNNING', manual_maintenance=0; UPDATE eq_equipment SET status='STOPPED' WHERE id=3; UPDATE sys_user SET status=1 WHERE id IN (5,6,4);" | Out-Null
$dutySql = (0..6 | ForEach-Object {
        $d = (Get-Date).AddDays($_).ToString('yyyy-MM-dd')
        "('$d',$($U.tech01),'验收排班',1),('$d',$($U.tech02),'验收排班',1)"
    }) -join ','
Sql "DELETE FROM sch_duty WHERE duty_date BETWEEN '$today' AND '$weekEnd'; INSERT INTO sch_duty(duty_date,technician_id,remark,created_by) VALUES $dutySql;" | Out-Null
Check '清场：工单/备件/补充报修清空' ((Sql 'SELECT COUNT(*) FROM rp_work_order') -eq '0' -and (Sql 'SELECT COUNT(*) FROM sp_part') -eq '0' -and (Sql 'SELECT COUNT(*) FROM rp_supplement') -eq '0')
Check '清场：本周排班 14 条' ((Sql "SELECT COUNT(*) FROM sch_duty WHERE duty_date BETWEEN '$today' AND '$weekEnd'") -eq '14')
Check '清场：设备 3 停用、其余运行中' ((Sql 'SELECT COUNT(*) FROM eq_equipment WHERE status <> ''RUNNING'' AND id <> 3') -eq '0')

# ---------- 1. AC-09 备件台账 / 库存调整 / 流水 ----------
Write-Host "`n=== 1. AC-09 备件台账与库存流水 ==="
$p1 = Api POST '/parts' $TEquip @{ name = '主轴轴承'; spec = 'NSK 6205ZZ'; unit = '个'; price = 120.50; stockQty = 10; safetyStock = 3 }
Check 'AC-09 新增备件成功' ($p1.Code -eq 0) $p1.Raw
Check 'AC-09 备件编号 PJ 前缀' ($p1.Data.partNo -like 'PJ*') $p1.Raw
Check 'AC-09 初始库存 10' ([int]$p1.Data.stockQty -eq 10) $p1.Raw
Check 'AC-09 库存高于安全库存 → 未低库存' ($p1.Data.lowStock -eq $false) $p1.Raw
$partId = $p1.Data.id

$p2 = Api POST '/parts' $TEquip @{ name = '密封圈'; spec = 'Φ35×3'; unit = '个'; price = 8.00; stockQty = 1; safetyStock = 5 }
Check 'AC-09 低库存备件新建成功' ($p2.Code -eq 0) $p2.Raw
Check 'AC-09 库存 1 ≤ 安全库存 5 → 低库存标记' ($p2.Data.lowStock -eq $true) $p2.Raw

$forbidPart = Api POST '/parts' $T1 @{ name = '技术员越权备件'; unit = '个'; price = 1; stockQty = 1 }
Check 'AC-09 技术员不能维护备件（403）' ($forbidPart.Status -eq 403) $forbidPart.Raw

$search = Api GET ("/parts?keyword=" + [uri]::EscapeDataString('轴承')) $TEquip
Check 'AC-09 关键字可命中名称' ($search.Code -eq 0 -and [int]$search.Data.total -eq 1) $search.Raw
$lowList = Api GET '/parts?lowStock=true' $TEquip
Check 'AC-09 低库存筛选只返回 1 条' ([int]$lowList.Data.total -eq 1) $lowList.Raw

$upd = Api PUT "/parts/$partId" $TEquip @{ name = '主轴轴承(进口)'; spec = 'NSK 6205ZZ'; unit = '个'; price = 130.00; safetyStock = 4 }
Check 'AC-09 修改备件成功' ($upd.Code -eq 0) $upd.Raw
Check 'AC-09 修改单价生效 130' ([decimal]$upd.Data.price -eq 130) $upd.Raw
Check 'AC-09 修改不改库存（仍为 10）' ([int]$upd.Data.stockQty -eq 10) $upd.Raw

$in1 = Api POST "/parts/$partId/stock-adjust" $TEquip @{ changeType = 'IN'; quantity = 5; remark = '验收入库' }
Check 'AC-09 入库 5 → 库存 15' ($in1.Code -eq 0 -and [int]$in1.Data.stockQty -eq 15) $in1.Raw
$adj = Api POST "/parts/$partId/stock-adjust" $TEquip @{ changeType = 'ADJUST'; quantity = -2; remark = '验收盘亏' }
Check 'AC-09 盘亏 -2 → 库存 13' ($adj.Code -eq 0 -and [int]$adj.Data.stockQty -eq 13) $adj.Raw
$neg = Api POST "/parts/$partId/stock-adjust" $TEquip @{ changeType = 'ADJUST'; quantity = -100; remark = '验收超调' }
Check 'AC-09 调整后为负被拒（400）' ($neg.Status -eq 400) $neg.Raw
Check 'AC-09 负数调整被拒后库存不变（13）' ((Sql "SELECT stock_qty FROM sp_part WHERE id=$partId") -eq '13')
$zero = Api POST "/parts/$partId/stock-adjust" $TEquip @{ changeType = 'IN'; quantity = 0; remark = '验收零' }
Check 'AC-09 入库数量必须大于 0（400）' ($zero.Status -eq 400) $zero.Raw

$logsForbid = Api GET "/parts/$partId/logs" $T1
Check 'AC-09 技术员不能看库存流水（403）' ($logsForbid.Status -eq 403) $logsForbid.Raw
$logs = Api GET "/parts/$partId/logs?pageNum=1&pageSize=20" $TEquip
Check 'AC-09 流水 3 条（初始库存 + 入库 + 盘亏）' ([int]$logs.Data.total -eq 3) $logs.Raw
$adjLog = @($logs.Data.list | Where-Object { $_.changeType -eq 'ADJUST' })[0]
Check 'AC-09 盘亏流水 before 15 / after 13' ([int]$adjLog.beforeQty -eq 15 -and [int]$adjLog.afterQty -eq 13) ($adjLog | ConvertTo-Json -Compress)
Check 'AC-09 流水带中文类型标签与操作人' ($adjLog.changeTypeLabel -eq '库存调整' -and $adjLog.operatorName -eq '王管理') ($adjLog | ConvertTo-Json -Compress)

$tmp = Api POST '/parts' $TEquip @{ name = '临时备件'; unit = '个'; price = 1; stockQty = 1; safetyStock = 0 }
$del = Api DELETE "/parts/$($tmp.Data.id)" $TEquip
Check 'AC-09 无领用记录的备件可删除' ($del.Code -eq 0) $del.Raw
Check 'AC-09 删除为逻辑删除（deleted=1）' ((Sql "SELECT deleted FROM sp_part WHERE id=$($tmp.Data.id)") -eq '1')

# ---------- 2. AC-09 备件领用 / 库存不足 / 缺件标记 ----------
Write-Host "`n=== 2. AC-09 备件领用与缺件标记 ==="
$w2 = ForceOrder 2 '液压站压力不足' $false
$w2Id = $w2.Data.workOrderId
Check 'AC-15 未勾选停机报修后设备仍为运行中' ((Api GET '/equipments/2' $TOp1).Data.status -eq 'RUNNING')
Check 'AC-15 未勾选停机报修仍占用设备锁（一设备一工单）' ((Sql 'SELECT COUNT(*) FROM rp_equipment_lock WHERE equipment_id=2') -eq '1')

$usageForbid = Api POST '/spare-usages' $T2 @{ workOrderId = $w2Id; partId = $partId; quantity = 1 }
Check 'AC-09 非本人技术员领用被拒（403）' ($usageForbid.Status -eq 403) $usageForbid.Raw
$usageOp = Api POST '/spare-usages' $TOp1 @{ workOrderId = $w2Id; partId = $partId; quantity = 1 }
Check 'AC-09 报修人不能领用备件（403）' ($usageOp.Status -eq 403) $usageOp.Raw

$use1 = Api POST '/spare-usages' $T1 @{ workOrderId = $w2Id; partId = $partId; quantity = 2 }
Check 'AC-09 领用 2 个成功' ($use1.Code -eq 0) $use1.Raw
Check 'AC-09 金额 = 数量 × 单价 = 260.00' ([decimal]$use1.Data.amount -eq 260.00) $use1.Raw
Check 'AC-09 领用后库存 13 → 11' ((Sql "SELECT stock_qty FROM sp_part WHERE id=$partId") -eq '11')
Check 'AC-09 领用流水 OUT 指向领用单' ((Sql "SELECT COUNT(*) FROM sp_stock_log WHERE part_id=$partId AND change_type='OUT' AND ref_id=$($use1.Data.id)") -eq '1')
$usagePage = Api GET "/spare-usages?workOrderId=$w2Id" $T1
Check 'AC-09 按工单查领用记录 1 条' ([int]$usagePage.Data.total -eq 1) $usagePage.Raw
Check 'AC-09 领用记录带备件号/规格/金额/领用人与时间' ($usagePage.Data.list[0].partNo -and $usagePage.Data.list[0].spec -and [decimal]$usagePage.Data.list[0].amount -eq 260.00 -and $usagePage.Data.list[0].usedByName -and $usagePage.Data.list[0].usedAt) ($usagePage.Raw)
$detailW2 = Api GET "/work-orders/$w2Id" $TEquip
Check 'AC-09 工单详情的备件领用区已回填' (@($detailW2.Data.usages).Count -eq 1) $detailW2.Raw

$p4 = Api POST '/parts' $TEquip @{ name = '油封'; spec = 'TC 30×45×8'; unit = '个'; price = 5.00; stockQty = 1; safetyStock = 2 }
$short = Api POST '/spare-usages' $T1 @{ workOrderId = $w2Id; partId = $p4.Data.id; quantity = 3 }
Check 'AC-09 申请数量超过库存被拒（400）' ($short.Status -eq 400) $short.Raw
Check 'AC-09 库存不足提示含备件名/当前库存/申请数量' ($short.Msg -like '*油封*1*3*') $short.Raw
Check 'AC-09 被拒后库存不变（1）' ((Sql "SELECT stock_qty FROM sp_part WHERE id=$($p4.Data.id)") -eq '1')
Check 'AC-09 被拒后未产生领用记录' ((Sql "SELECT COUNT(*) FROM sp_usage WHERE part_id=$($p4.Data.id)") -eq '0')
$delUsed = Api DELETE "/parts/$partId" $TEquip
Check 'AC-09 已有领用记录的备件不可删除（400）' ($delUsed.Status -eq 400) $delUsed.Raw

$flag = Api POST "/work-orders/$w2Id/shortage" $T1 @{ flag = $true; remark = '主轴轴承需外购' }
Check 'AC-09 缺件标记成功' ($flag.Code -eq 0) $flag.Raw
Check 'AC-09 shortage_flag 落库为 1' ((Sql "SELECT shortage_flag FROM rp_work_order WHERE id=$w2Id") -eq '1')
Check 'AC-09 设备管理员收到缺件通知' ((Sql "SELECT COUNT(*) FROM nt_message WHERE receiver_id=$($U.equip) AND msg_type='ORDER_SHORTAGE' AND ref_id=$w2Id") -eq '1')
Check 'AC-09 缺件通知内容含工单号与备注' ((Sql "SELECT content FROM nt_message WHERE receiver_id=$($U.equip) AND msg_type='ORDER_SHORTAGE' AND ref_id=$w2Id") -like "*$($w2.Data.orderNo)*主轴轴承需外购*")
$unflag = Api POST "/work-orders/$w2Id/shortage" $T1 @{ flag = $false }
Check 'AC-09 取消缺件标记成功' ($unflag.Code -eq 0) $unflag.Raw
Check 'AC-09 取消后 shortage_flag=0' ((Sql "SELECT shortage_flag FROM rp_work_order WHERE id=$w2Id") -eq '0')
$flagAgain = Api POST "/work-orders/$w2Id/shortage" $T1 @{ flag = $true; remark = '待补件关闭验证' }
Api POST "/work-orders/$w2Id/complete" $T1 @{ faultCause = '液压泵磨损导致压力不足'; repairAction = '更换液压泵与密封件并调压'; workHours = 2.5 } | Out-Null
$allowedTech = Api GET "/work-orders/$w2Id" $T1
Check 'AC-11 待确认工单对技术员开放缺件标记' (@($allowedTech.Data.allowedActions) -contains 'SHORTAGE') $allowedTech.Raw
Check 'AC-11 待确认工单对设备管理员开放确认/驳回' (((Api GET "/work-orders/$w2Id" $TEquip).Data.allowedActions) -contains 'CONFIRM' -and ((Api GET "/work-orders/$w2Id" $TEquip).Data.allowedActions) -contains 'REJECT')
$closeW2 = Api POST "/work-orders/$w2Id/confirm" $TEquip @{ remark = '验收确认（缺件关闭）' }
Check 'AC-11 缺件工单可被确认关闭' ($closeW2.Code -eq 0 -and $closeW2.Data.status -eq 'CLOSED') $closeW2.Raw
Check 'AC-11 关闭后仍保留缺件标记（缺件关闭）' ((Sql "SELECT CONCAT(shortage_flag,'/',status) FROM rp_work_order WHERE id=$w2Id") -eq '1/CLOSED')
Check 'AC-11 确认后设备 2 锁释放' ((Sql 'SELECT COUNT(*) FROM rp_equipment_lock WHERE equipment_id=2') -eq '0')
Check 'AC-11 确认后设备 2 恢复运行中' ((Api GET '/equipments/2' $TEquip).Data.status -eq 'RUNNING')

# ---------- 3. AC-10 报完成 ----------
Write-Host "`n=== 3. AC-10 报完成校验与停机时长 ==="
$w1 = ForceOrder 1 '主轴异响，转速不稳' $true
$w1Id = $w1.Data.workOrderId
$w1No = $w1.Data.orderNo
Check 'AC-15 勾选停机报修后设备为维修中' ((Api GET '/equipments/1' $TOp1).Data.status -eq 'MAINTENANCE')
Sql "UPDATE rp_request SET downtime_start = NOW() - INTERVAL 30 MINUTE WHERE id=$($w1.Data.requestId);" | Out-Null

$badCause = Api POST "/work-orders/$w1Id/complete" $T1 @{ faultCause = '异响'; repairAction = '已更换主轴轴承并试运行'; workHours = 1 }
Check 'AC-10 故障原因少于 5 字被拒（400）' ($badCause.Status -eq 400) $badCause.Raw
$badAction = Api POST "/work-orders/$w1Id/complete" $T1 @{ faultCause = '主轴轴承磨损'; repairAction = '修好'; workHours = 1 }
Check 'AC-10 处理措施少于 5 字被拒（400）' ($badAction.Status -eq 400) $badAction.Raw
$badHours0 = Api POST "/work-orders/$w1Id/complete" $T1 @{ faultCause = '主轴轴承磨损'; repairAction = '更换轴承并试运行'; workHours = 0 }
Check 'AC-10 工时 0 被拒（400）' ($badHours0.Status -eq 400) $badHours0.Raw
$badHoursBig = Api POST "/work-orders/$w1Id/complete" $T1 @{ faultCause = '主轴轴承磨损'; repairAction = '更换轴承并试运行'; workHours = 800 }
Check 'AC-10 工时 800 被拒（400）' ($badHoursBig.Status -eq 400) $badHoursBig.Raw
$noRecovery = Api POST "/work-orders/$w1Id/complete" $T1 @{ faultCause = '主轴轴承磨损'; repairAction = '更换轴承并试运行'; workHours = 1.5 }
Check 'AC-10 停机工单缺恢复时间被拒（400）' ($noRecovery.Status -eq 400 -and $noRecovery.Msg -like '*恢复时间*') $noRecovery.Raw
$early = (Get-Date).AddMinutes(-90).ToString('yyyy-MM-dd HH:mm:ss')
$earlyRes = Api POST "/work-orders/$w1Id/complete" $T1 @{ faultCause = '主轴轴承磨损'; repairAction = '更换轴承并试运行'; workHours = 1.5; recoveryTime = $early }
Check 'AC-10 恢复时间早于停机开始被拒（400）' ($earlyRes.Status -eq 400) $earlyRes.Raw
$future = (Get-Date).AddHours(1).ToString('yyyy-MM-dd HH:mm:ss')
$futureRes = Api POST "/work-orders/$w1Id/complete" $T1 @{ faultCause = '主轴轴承磨损'; repairAction = '更换轴承并试运行'; workHours = 1.5; recoveryTime = $future }
Check 'AC-10 恢复时间晚于当前时间被拒（400）' ($futureRes.Status -eq 400) $futureRes.Raw
Check 'AC-10 校验失败后工单仍在维修中' ((Sql "SELECT status FROM rp_work_order WHERE id=$w1Id") -eq 'IN_PROGRESS')

$otherTech = Api POST "/work-orders/$w1Id/complete" $T2 @{ faultCause = '主轴轴承磨损'; repairAction = '更换轴承并试运行'; workHours = 1.5; recoveryTime = (& $nowStr) }
Check 'AC-10 他人工单不能报完成（403）' ($otherTech.Status -eq 403) $otherTech.Raw

$recovery = & $nowStr
$done = Api POST "/work-orders/$w1Id/complete" $T1 @{ faultCause = '主轴轴承磨损，润滑不足'; repairAction = '更换主轴轴承并重新对刀试运行'; workHours = 2; recoveryTime = $recovery }
Check 'AC-10 合法报完成成功' ($done.Code -eq 0) $done.Raw
Check 'AC-10 工单状态变为待确认' ($done.Data.status -eq 'WAITING_CONFIRM') $done.Raw
$expectMin = [int](Sql "SELECT TIMESTAMPDIFF(MINUTE, downtime_start, '$recovery') FROM rp_request WHERE id=$($w1.Data.requestId)")
Check "AC-10 停机时长 = 恢复时间 - 停机开始（$expectMin 分钟）" ([int]$done.Data.downtimeMinutes -eq $expectMin) ("actual=" + $done.Data.downtimeMinutes)
Check 'AC-10 停机时长约 30 分钟' ([int]$done.Data.downtimeMinutes -ge 29 -and [int]$done.Data.downtimeMinutes -le 31) ("actual=" + $done.Data.downtimeMinutes)
Check 'AC-10 主管收到维修完成通知' ((Sql "SELECT COUNT(*) FROM nt_message WHERE receiver_id=$($U.sup01) AND msg_type='ORDER_COMPLETED' AND ref_id=$w1Id") -eq '1')
Check 'AC-10 设备管理员收到维修完成通知' ((Sql "SELECT COUNT(*) FROM nt_message WHERE receiver_id=$($U.equip) AND msg_type='ORDER_COMPLETED' AND ref_id=$w1Id") -eq '1')
$detailDone = Api GET "/work-orders/$w1Id" $TEquip
Check 'AC-10 详情记录故障原因/措施/工时/恢复时间' ($detailDone.Data.faultCause -and $detailDone.Data.repairAction -and [decimal]$detailDone.Data.workHours -eq 2 -and $detailDone.Data.recoveryTime) ($detailDone.Raw)
Check 'AC-10 完成日志含工时与停机分钟' ((Sql "SELECT remark FROM rp_work_order_log WHERE work_order_id=$w1Id AND action='COMPLETE'") -like "*工时 2*停机 $expectMin 分钟*")

# ---------- 4. AC-11 主管驳回与确认 ----------
Write-Host "`n=== 4. AC-11 主管驳回与确认 ==="
$rejTech = Api POST "/work-orders/$w1Id/reject" $T1 @{ reason = '技术员无权驳回' }
Check 'AC-11 技术员不能驳回（403）' ($rejTech.Status -eq 403) $rejTech.Raw
$rejOther = Api POST "/work-orders/$w1Id/reject" $TOp2 @{ reason = '其他车间尝试驳回' }
Check 'AC-11 其他车间操作人被拒（403）' ($rejOther.Status -eq 403) $rejOther.Raw
$rejEmpty = Api POST "/work-orders/$w1Id/reject" $TSup @{ reason = '   ' }
Check 'AC-11 驳回不填原因被拒（400）' ($rejEmpty.Status -eq 400) $rejEmpty.Raw
$rej = Api POST "/work-orders/$w1Id/reject" $TSup @{ reason = '未更换密封件，异响仍在' }
Check 'AC-11 主管驳回成功' ($rej.Code -eq 0 -and $rej.Data.status -eq 'IN_PROGRESS') $rej.Raw
Check 'AC-11 驳回后 reject_count=1' ((Sql "SELECT reject_count FROM rp_work_order WHERE id=$w1Id") -eq '1')
Check 'AC-11 驳回原因落库' ((Sql "SELECT reject_reason FROM rp_work_order WHERE id=$w1Id") -eq '未更换密封件，异响仍在')
Check 'AC-11 技术员收到含原因的驳回通知' ((Sql "SELECT content FROM nt_message WHERE receiver_id=$($U.tech01) AND msg_type='ORDER_REJECTED' AND ref_id=$w1Id") -like '*未更换密封件*')

$prioForbid = Api PUT "/work-orders/$w1Id/priority" $T1 @{ priority = 'URGENT'; reason = '越权' }
Check 'AC-11 技术员不能调整优先级（403）' ($prioForbid.Status -eq 403) $prioForbid.Raw
$prioBad = Api PUT "/work-orders/$w1Id/priority" $TEquip @{ priority = 'SUPER'; reason = '非法值' }
Check 'AC-11 非法优先级被拒（400）' ($prioBad.Status -eq 400) $prioBad.Raw
$prio = Api PUT "/work-orders/$w1Id/priority" $TEquip @{ priority = 'URGENT'; reason = '影响整线交期' }
Check 'AC-11 调整优先级成功（一般 → 紧急）' ($prio.Code -eq 0 -and $prio.Data.priority -eq 'URGENT') $prio.Raw
Check 'AC-11 优先级变更日志含前后值' ((Sql "SELECT remark FROM rp_work_order_log WHERE work_order_id=$w1Id AND action='PRIORITY_CHANGE'") -like '*一般*紧急*')

Api POST "/work-orders/$w1Id/complete" $T1 @{ faultCause = '主轴轴承磨损，润滑不足'; repairAction = '更换主轴轴承、密封件并重新对刀试运行'; workHours = 3; recoveryTime = (& $nowStr) } | Out-Null
$confirm = Api POST "/work-orders/$w1Id/confirm" $TSup @{ remark = '验收确认关闭' }
Check 'AC-11 主管确认关闭成功' ($confirm.Code -eq 0 -and $confirm.Data.status -eq 'CLOSED') $confirm.Raw
Check 'AC-11 确认后设备 1 锁释放' ((Sql 'SELECT COUNT(*) FROM rp_equipment_lock WHERE equipment_id=1') -eq '0')
Check 'AC-11 确认后设备 1 恢复运行中' ((Api GET '/equipments/1' $TEquip).Data.status -eq 'RUNNING')
Check 'AC-11 报修人收到关闭通知' ((Sql "SELECT COUNT(*) FROM nt_message WHERE receiver_id=$($U.op01) AND msg_type='ORDER_CLOSED' AND ref_id=$w1Id") -eq '1')
Check 'AC-11 closed_at / confirmed_at 已写入' ((Sql "SELECT COUNT(*) FROM rp_work_order WHERE id=$w1Id AND closed_at IS NOT NULL AND confirmed_at IS NOT NULL") -eq '1')
Check 'AC-11 确认日志 CONFIRM 存在' ((Sql "SELECT COUNT(*) FROM rp_work_order_log WHERE work_order_id=$w1Id AND action='CONFIRM'") -eq '1')
$againComplete = Api POST "/work-orders/$w1Id/complete" $T1 @{ faultCause = '重复报完成测试'; repairAction = '重复报完成测试'; workHours = 1; recoveryTime = (& $nowStr) }
Check 'AC-12 已关闭工单不可再流转（400）' ($againComplete.Status -eq 400) $againComplete.Raw
$againConfirm = Api POST "/work-orders/$w1Id/confirm" $TEquip @{ remark = '重复确认' }
Check 'AC-12 已关闭工单不可重复确认（400）' ($againConfirm.Status -eq 400) $againConfirm.Raw

# ---------- 5. AC-14 补充报修 ----------
Write-Host "`n=== 5. AC-14 补充报修 ==="
$w3 = ForceOrder 4 '刀库换刀卡滞' $false
$w3Id = $w3.Data.workOrderId
$orderCnt = Sql 'SELECT COUNT(*) FROM rp_work_order'
$lockCnt = Sql 'SELECT COUNT(*) FROM rp_equipment_lock'
$beforeW3 = Sql "SELECT CONCAT(status,'|',DATE_FORMAT(assigned_at,'%Y-%m-%d %H:%i:%s')) FROM rp_work_order WHERE id=$w3Id"

$s1 = Api POST '/supplements' $TSup @{ workOrderId = $w3Id; supplementDesc = '顺带检查液压油管渗油'; photos = @('https://example.com/c.jpg') }
Check 'AC-14 同车间账号提交补充报修成功' ($s1.Code -eq 0) $s1.Raw
Check 'AC-14 补充报修单号 BC 前缀、状态待同意' ($s1.Data.supplementNo -like 'BC*' -and $s1.Data.status -eq 'PENDING_APPROVAL') $s1.Raw
Check 'AC-14 未创建新工单' ((Sql 'SELECT COUNT(*) FROM rp_work_order') -eq $orderCnt)
Check 'AC-14 未新增设备锁' ((Sql 'SELECT COUNT(*) FROM rp_equipment_lock') -eq $lockCnt)
Check 'AC-14 原工单状态与 assigned_at 未变化' ((Sql "SELECT CONCAT(status,'|',DATE_FORMAT(assigned_at,'%Y-%m-%d %H:%i:%s')) FROM rp_work_order WHERE id=$w3Id") -eq $beforeW3)
Check 'AC-14 主报修人收到待确认通知' ((Sql "SELECT COUNT(*) FROM nt_message WHERE receiver_id=$($U.op01) AND msg_type='SUPPLEMENT_SUBMITTED' AND ref_id=$($s1.Data.id)") -eq '1')
$pendOp = Api GET '/supplements/pending' $TOp1
Check 'AC-14 主报修人待办含该单且可同意' (@($pendOp.Data | Where-Object { $_.id -eq $s1.Data.id -and $_.canApprove -and $_.pendingReason -eq '待您确认' }).Count -eq 1) $pendOp.Raw
$pendEquip = Api GET '/supplements/pending' $TEquip
Check 'AC-14 未超时且主报修人在岗时设备管理员不可代行' (@($pendEquip.Data | Where-Object { $_.id -eq $s1.Data.id }).Count -eq 0) $pendEquip.Raw

$selfApprove = Api POST "/supplements/$($s1.Data.id)/approve" $TSup
Check 'AC-14 申请人自行同意被拒（403）' ($selfApprove.Status -eq 403) $selfApprove.Raw
$equipApprove = Api POST "/supplements/$($s1.Data.id)/approve" $TEquip
Check 'AC-14 非主报人非主管不可同意（403）' ($equipApprove.Status -eq 403) $equipApprove.Raw
$otherApprove = Api POST "/supplements/$($s1.Data.id)/approve" $TOp2
Check 'AC-14 其他车间操作人不可同意（403）' ($otherApprove.Status -eq 403) $otherApprove.Raw
$ok1 = Api POST "/supplements/$($s1.Data.id)/approve" $TOp1
Check 'AC-14 主报修人同意成功' ($ok1.Code -eq 0 -and $ok1.Data.status -eq 'MERGED') $ok1.Raw
Check 'AC-14 同意后 is_proxy=false' ($ok1.Data.isProxy -eq $false) $ok1.Raw
Check 'AC-14 技术员收到并入通知' ((Sql "SELECT COUNT(*) FROM nt_message WHERE receiver_id=$($U.tech01) AND msg_type='SUPPLEMENT_MERGED' AND ref_id=$($s1.Data.id)") -eq '1')
Check 'AC-14 申请人收到并入通知' ((Sql "SELECT COUNT(*) FROM nt_message WHERE receiver_id=$($U.sup01) AND msg_type='SUPPLEMENT_MERGED' AND ref_id=$($s1.Data.id)") -eq '1')
$detailW3 = Api GET "/work-orders/$w3Id" $TEquip
Check 'AC-14 补充内容进入工单补充说明区' (@($detailW3.Data.supplements | Where-Object { $_.id -eq $s1.Data.id -and $_.status -eq 'MERGED' }).Count -eq 1) ($detailW3.Data.supplements | ConvertTo-Json -Compress)
Check 'AC-14 工单日志记录 SUPPLEMENT_MERGE' ((Sql "SELECT COUNT(*) FROM rp_work_order_log WHERE work_order_id=$w3Id AND action='SUPPLEMENT_MERGE'") -eq '1')
$mergeWithdraw = Api POST "/supplements/$($s1.Data.id)/withdraw" $TSup
Check 'AC-14 已并入的补充报修不可撤回（400）' ($mergeWithdraw.Status -eq 400) $mergeWithdraw.Raw

$s2 = Api POST '/supplements' $TOp1 @{ workOrderId = $w3Id; supplementDesc = '操作面板指示灯也需更换' }
$s2Self = Api POST "/supplements/$($s2.Data.id)/approve" $TOp1
Check 'AC-14 主报修人自己提交后自行同意被拒（403）' ($s2Self.Status -eq 403) $s2Self.Raw
$s2WithdrawOther = Api POST "/supplements/$($s2.Data.id)/withdraw" $TSup
Check 'AC-14 非申请人不能撤回（403）' ($s2WithdrawOther.Status -eq 403) $s2WithdrawOther.Raw
$s2Withdraw = Api POST "/supplements/$($s2.Data.id)/withdraw" $TOp1
Check 'AC-14 申请人可撤回（WITHDRAWN）' ($s2Withdraw.Code -eq 0 -and $s2Withdraw.Data.status -eq 'WITHDRAWN') $s2Withdraw.Raw

$s3 = Api POST '/supplements' $TSup @{ workOrderId = $w3Id; supplementDesc = '刀库护罩松动' }
$s3Empty = Api POST "/supplements/$($s3.Data.id)/reject" $TOp1 @{ reason = '' }
Check 'AC-14 拒绝不填原因被拒（400）' ($s3Empty.Status -eq 400) $s3Empty.Raw
$s3Rej = Api POST "/supplements/$($s3.data.id)/reject" $TOp1 @{ reason = '描述不清，请补充位置照片' }
Check 'AC-14 主报修人拒绝成功（REJECTED）' ($s3Rej.Code -eq 0 -and $s3Rej.Data.status -eq 'REJECTED') $s3Rej.Raw
Check 'AC-14 申请人收到拒绝通知' ((Sql "SELECT content FROM nt_message WHERE receiver_id=$($U.sup01) AND msg_type='SUPPLEMENT_REJECTED' AND ref_id=$($s3.Data.id)") -like '*描述不清*')

# 超 4 小时未处理 → 代行提醒 + 主管代行
$s4 = Api POST '/supplements' $TOp1 @{ workOrderId = $w3Id; supplementDesc = '冷却液管路需清洗' }
Sql "UPDATE rp_supplement SET created_at = NOW() - INTERVAL 5 HOUR WHERE id=$($s4.Data.id);" | Out-Null
$notifyRun = Api POST '/supplements/timeout-notify' $TA
Check 'AC-14 代行提醒巡检可手动触发' ($notifyRun.Code -eq 0 -and [int]$notifyRun.Data -ge 1) $notifyRun.Raw
Check 'AC-14 超 4 小时后主管收到代行提醒' ((Sql "SELECT COUNT(*) FROM nt_message WHERE receiver_id=$($U.sup01) AND msg_type='SUPPLEMENT_TIMEOUT' AND ref_id=$($s4.Data.id)") -eq '1')
Check 'AC-14 超 4 小时后设备管理员收到代行提醒' ((Sql "SELECT COUNT(*) FROM nt_message WHERE receiver_id=$($U.equip) AND msg_type='SUPPLEMENT_TIMEOUT' AND ref_id=$($s4.Data.id)") -ge 1)
Check 'AC-14 代行提醒只发一次（notified_proxy_at 落库）' ((Sql "SELECT notified_proxy_at IS NOT NULL FROM rp_supplement WHERE id=$($s4.Data.id)") -eq '1')
$pendSup4 = Api GET '/supplements/pending' $TSup
Check 'AC-14 主管待办出现可代行单（含超时原因）' (@($pendSup4.Data | Where-Object { $_.id -eq $s4.Data.id -and $_.canApprove -and $_.pendingReason -like '*超 4 小时*' }).Count -eq 1) $pendSup4.Raw
$proxyOk = Api POST "/supplements/$($s4.Data.id)/approve" $TSup
Check 'AC-14 主管代行同意成功且 is_proxy=1' ($proxyOk.Code -eq 0 -and $proxyOk.Data.isProxy -eq $true -and $proxyOk.Data.status -eq 'MERGED') $proxyOk.Raw
Check 'AC-14 代行通知标注「代行同意」' ((Sql "SELECT content FROM nt_message WHERE msg_type='SUPPLEMENT_MERGED' AND ref_id=$($s4.Data.id)") -like '*代行同意*')
Check 'AC-14 代行日志标注「代 陈生产 同意」' ((Sql "SELECT remark FROM rp_work_order_log WHERE work_order_id=$w3Id AND action='SUPPLEMENT_MERGE' ORDER BY id DESC LIMIT 1") -like '*代 陈生产 同意*')

# 主报修人停用 → 主管代行
$s5 = Api POST '/supplements' $T1 @{ workOrderId = $w3Id; supplementDesc = '防护门连锁开关偶发失效' }
$dis = Api PUT "/system/users/$($U.op01)/status" $TA @{ status = 0 }
Check 'AC-14 前置：停用主报修人 op01' ($dis.Code -eq 0) $dis.Raw
$pendSup5 = Api GET '/supplements/pending' $TSup
Check 'AC-14 主报修人停用后主管可代行' (@($pendSup5.Data | Where-Object { $_.id -eq $s5.Data.id -and $_.canApprove }).Count -eq 1) $pendSup5.Raw
$proxy5 = Api POST "/supplements/$($s5.Data.id)/approve" $TSup
Check 'AC-14 主报修人停用时代行成功（is_proxy=1）' ($proxy5.Code -eq 0 -and $proxy5.Data.isProxy -eq $true) $proxy5.Raw
$en = Api PUT "/system/users/$($U.op01)/status" $TA @{ status = 1 }
Check 'AC-14 恢复 op01 启用状态' ($en.Code -eq 0) $en.Raw
$TOp1 = Login 'op01'

# 待同意期间关闭原工单 → 自动失效
$s6 = Api POST '/supplements' $TSup @{ workOrderId = $w3Id; supplementDesc = '主轴冷却风扇异响' }
Api POST "/work-orders/$w3Id/complete" $T1 @{ faultCause = '换刀机构缺润滑'; repairAction = '清洗换刀机构并补充润滑脂'; workHours = 1.5 } | Out-Null
Api POST "/work-orders/$w3Id/confirm" $TSup @{ remark = '验收确认（补充报修失效验证）' } | Out-Null
Check 'AC-14 工单关闭后待同意补充报修自动失效（INVALID）' ((Sql "SELECT status FROM rp_supplement WHERE id=$($s6.Data.id)") -eq 'INVALID')
Check 'AC-14 失效后申请人收到通知' ((Sql "SELECT content FROM nt_message WHERE receiver_id=$($U.sup01) AND msg_type='SUPPLEMENT_INVALID' AND ref_id=$($s6.Data.id)") -like '*已失效*')
$reopen = Api POST '/repairs' $TOp1 @{ equipmentId = 4; faultDesc = '关闭后重新报修验证'; priority = 'NORMAL' }
Check 'AC-14 原工单关闭后设备可正常报修' ($reopen.Code -eq 0) $reopen.Raw
$reopenId = $reopen.Data.workOrderId
Api POST "/work-orders/$reopenId/cancel" $TEquip @{ reason = '验收清场'; equipmentRestored = $true } | Out-Null

# ---------- 6. AC-15 设备状态联动矩阵 ----------
Write-Host "`n=== 6. AC-15 设备状态联动矩阵 ==="
$stoppedCode = Sql 'SELECT code FROM eq_equipment WHERE id=3'
$repStopped = Api POST '/repairs' $TOp1 @{ equipmentId = 3; faultDesc = '停用设备尝试报修'; priority = 'NORMAL' }
Check 'AC-15 停用设备不可报修（400）' ($repStopped.Status -eq 400) $repStopped.Raw
$scanStopped = Api GET "/equipments/scan?code=$stoppedCode" $TOp1
Check 'AC-15 停用设备扫码可见状态为停用' ($scanStopped.Code -eq 0 -and $scanStopped.Data.equipment.status -eq 'STOPPED') $scanStopped.Raw

$w4 = Api POST '/repairs' $TOp1 @{ equipmentId = 6; faultDesc = '未开工取消验证'; priority = 'NORMAL' }
$cancel4 = Api POST "/work-orders/$($w4.Data.workOrderId)/cancel" $TEquip @{ reason = '验收：未开工取消'; equipmentRestored = $true }
Check 'AC-15 未开工取消后工单为已取消' ($cancel4.Code -eq 0 -and $cancel4.Data.status -eq 'CANCELLED') $cancel4.Raw
Check 'AC-15 未开工取消后设备恢复运行中' ((Api GET '/equipments/6' $TEquip).Data.status -eq 'RUNNING')

$w5 = ForceOrder 5 '活动工单锁定验证' $false
$stopActive = Api PUT '/equipments/5/status' $TEquip @{ targetStatus = 'STOPPED'; remark = '验收尝试停用' }
Check 'AC-15 有活动工单时停用被拒（400）' ($stopActive.Status -eq 400) $stopActive.Raw
Check 'AC-15 拒绝提示含未关闭工单号' ($stopActive.Msg -like "*$($w5.Data.orderNo)*") $stopActive.Raw
$scrapActive = Api PUT '/equipments/5/status' $TEquip @{ targetStatus = 'SCRAPPED'; remark = '验收尝试报废' }
Check 'AC-15 有活动工单时报废被拒（400）' ($scrapActive.Status -eq 400) $scrapActive.Raw
Api POST "/work-orders/$($w5.Data.workOrderId)/cancel" $TEquip @{ reason = '验收清场'; equipmentRestored = $true } | Out-Null

$scrap = Api PUT '/equipments/12/status' $TEquip @{ targetStatus = 'SCRAPPED'; remark = '验收报废' }
Check 'AC-15 报废设备成功' ($scrap.Code -eq 0 -and $scrap.Data.status -eq 'SCRAPPED') $scrap.Raw
$resume = Api PUT '/equipments/12/status' $TEquip @{ targetStatus = 'RUNNING'; remark = '验收恢复' }
Check 'AC-15 报废设备不可恢复启用（400）' ($resume.Status -eq 400) $resume.Raw
$repScrap = Api POST '/repairs' $TOp2 @{ equipmentId = 12; faultDesc = '报废设备尝试报修'; priority = 'NORMAL' }
Check 'AC-15 报废设备不可报修（400）' ($repScrap.Status -eq 400) $repScrap.Raw

$w6 = ForceOrder 7 '补充报修停用拦截验证' $false
Sql 'UPDATE eq_equipment SET status=''STOPPED'' WHERE id=7;' | Out-Null
$sStop = Api POST '/supplements' $TOp1 @{ workOrderId = $w6.Data.workOrderId; supplementDesc = '停用设备补充报修尝试' }
Check 'AC-15 停用设备不可提交补充报修（400）' ($sStop.Status -eq 400) $sStop.Raw
Sql 'UPDATE eq_equipment SET status=''RUNNING'' WHERE id=7; UPDATE eq_equipment SET status=''RUNNING'' WHERE id=12;' | Out-Null
Api POST "/work-orders/$($w6.Data.workOrderId)/cancel" $TEquip @{ reason = '验收清场'; equipmentRestored = $true } | Out-Null

# ---------- 7. AC-13 排班复验 ----------
Write-Host "`n=== 7. AC-13 排班约束复验 ==="
$d40 = (Get-Date).AddDays(40).ToString('yyyy-MM-dd')
Sql "DELETE FROM sch_duty WHERE duty_date='$d40';" | Out-Null
$nonTech = Api POST '/schedules' $TEquip @{ dutyDate = $d40; technicianIds = @($U.op01) }
Check 'AC-13 指定非技术员为值班人被拒（400）' ($nonTech.Status -eq 400) $nonTech.Raw
$dup = Api POST '/schedules' $TEquip @{ dutyDate = $today; technicianIds = @($U.tech02) }
Check 'AC-13 同日重复排班被拒（400）' ($dup.Status -eq 400) $dup.Raw
Api PUT "/system/users/$($U.tech02)/status" $TA @{ status = 0 } | Out-Null
$disabled = Api POST '/schedules' $TEquip @{ dutyDate = $d40; technicianIds = @($U.tech02) }
Check 'AC-13 指定停用用户为值班人被拒（400）' ($disabled.Status -eq 400) $disabled.Raw
Api PUT "/system/users/$($U.tech02)/status" $TA @{ status = 1 } | Out-Null
Check 'AC-13 恢复 tech02 启用状态' ((Sql "SELECT status FROM sys_user WHERE id=$($U.tech02)") -eq '1')

# ---------- 8. 通知接口 ----------
Write-Host "`n=== 8. 通知接口（含未读筛选） ==="
$unread = Api GET '/notifications/unread-count' $TOp1
Check '通知未读数可查' ($unread.Code -eq 0 -and [int]$unread.Data.count -ge 1) $unread.Raw
$only = Api GET '/notifications?pageNum=1&pageSize=50&unreadOnly=true' $TOp1
Check 'unreadOnly 只返回未读' ($only.Code -eq 0 -and @($only.Data.list | Where-Object { $_.isRead -eq $true }).Count -eq 0) $only.Raw
$noSuch = Api POST '/notifications/999999/read' $TOp1
Check '标记不存在的通知返回 404' ($noSuch.Status -eq 404) $noSuch.Raw
Api POST '/notifications/read-all' $TOp1 | Out-Null
Check '全部已读后未读数为 0' ([int]((Api GET '/notifications/unread-count' $TOp1).Data.count) -eq 0)

# ---------- 汇总 ----------
Write-Host "`n================ M3 验收结果 ================"
Write-Host ("通过 {0} / 失败 {1}" -f $pass, $fail)
if ($fail -gt 0) { Write-Host ("失败项：" + ($failDetail -join '；')) -ForegroundColor Red; exit 1 }
Write-Host 'AC-09 ~ AC-15 全部通过' -ForegroundColor Green
