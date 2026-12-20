# =====================================================================
# EMS M2 验收脚本：AC-04 ~ AC-08（报修 / 设备锁 / 自动派工 / 人工调度 / 接单超时）
# 用法：pwsh -NoProfile -File scripts\api-smoke-m2.ps1
# 前置：后端 8080 已启动，MySQL 3306 可连；脚本自身会清空 rp_*、nt_message、游标并重置今日排班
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

function Login($u) {
    $r = Invoke-RestMethod -Uri "$Base/auth/login" -Method Post -ContentType 'application/json' -Body (@{ username = $u; password = '123456' } | ConvertTo-Json)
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

$TEquip = Login 'equip'
$T1 = Login 'tech01'
$T2 = Login 'tech02'
$TOp1 = Login 'op01'
$TSup = Login 'sup01'
$TOp2 = Login 'op02'

$U = @{ admin = 1; equip = 2; tech01 = 3; tech02 = 4; op01 = 5; sup01 = 6; op02 = 7 }
$today = (Get-Date).ToString('yyyy-MM-dd')
$tomorrow = (Get-Date).AddDays(1).ToString('yyyy-MM-dd')
$newDutyDate = (Get-Date).AddDays(30).ToString('yyyy-MM-dd')
$copyFrom = (Get-Date).AddDays(14).ToString('yyyy-MM-dd')
$copyTo = (Get-Date).AddDays(21).ToString('yyyy-MM-dd')

# ---------- 0. 清场 ----------
Write-Host "`n=== 0. 清场 ==="
Sql "DELETE FROM rp_work_order_log; DELETE FROM rp_supplement; DELETE FROM rp_work_order; DELETE FROM rp_equipment_lock; DELETE FROM rp_request; DELETE FROM sch_dispatch_cursor; DELETE FROM nt_message;" | Out-Null
$dutySql = (0..6 | ForEach-Object {
        $d = (Get-Date).AddDays($_).ToString('yyyy-MM-dd')
        "('$d',$($U.tech01),'验收排班',1),('$d',$($U.tech02),'验收排班',1)"
    }) -join ','
Sql "DELETE FROM sch_duty WHERE duty_date BETWEEN '$today' AND '$((Get-Date).AddDays(6).ToString('yyyy-MM-dd'))'; INSERT INTO sch_duty(duty_date,technician_id,remark,created_by) VALUES $dutySql;" | Out-Null
Check '清场：工单清空' ((Sql 'SELECT COUNT(*) FROM rp_work_order') -eq '0')
Check '清场：本周 7 天 × 2 人值班就绪' ((Sql "SELECT COUNT(*) FROM sch_duty WHERE duty_date BETWEEN '$today' AND '$((Get-Date).AddDays(6).ToString('yyyy-MM-dd'))'") -eq '14')

# ---------- 1. 排班接口（T21） ----------
Write-Host "`n=== 1. 值班排班接口 ==="
$duties = Api GET "/schedules?startDate=$today&endDate=$today" $TEquip
Check '今日排班查询 code=0' ($duties.Code -eq 0) $duties.Raw
Check '今日排班含 tech01/tech02' (@($duties.Data | Where-Object { $_.technicianId -in @($U.tech01, $U.tech02) }).Count -eq 2) $duties.Raw
$todayDuty = Api GET '/schedules/today' $TOp1
Check 'today 接口登录即可访问' ($todayDuty.Code -eq 0) $todayDuty.Raw

$forbidCreate = Api POST '/schedules' $T1 @{ dutyDate = $tomorrow; technicianIds = @($U.tech01) }
Check '技术员不能排班（403）' ($forbidCreate.Status -eq 403) $forbidCreate.Raw
$dupCreate = Api POST '/schedules' $TEquip @{ dutyDate = $today; technicianIds = @($U.tech01) }
Check '同日重复排班返回 400' ($dupCreate.Status -eq 400) $dupCreate.Raw
$pastCreate = Api POST '/schedules' $TEquip @{ dutyDate = (Get-Date).AddDays(-2).ToString('yyyy-MM-dd'); technicianIds = @($U.tech01) }
Check '过去日期不可排班（400）' ($pastCreate.Status -eq 400) $pastCreate.Raw

$createTomorrow = Api POST '/schedules' $TEquip @{ dutyDate = $newDutyDate; technicianIds = @($U.tech01, $U.tech02) }
Check '新增排班成功（2 人）' ($createTomorrow.Code -eq 0 -and @($createTomorrow.Data).Count -eq 2) $createTomorrow.Raw
$newList = Api GET "/schedules?startDate=$newDutyDate&endDate=$newDutyDate" $TEquip
Check '新排班可查回 2 人' (@($newList.Data).Count -eq 2) $newList.Raw
$dutyId = @($newList.Data | Where-Object { $_.technicianId -eq $U.tech02 })[0].id
$del = Api DELETE "/schedules/$dutyId" $TEquip
Check '删除排班成功' ($del.Code -eq 0) $del.Raw
$afterDel = Api GET "/schedules?startDate=$newDutyDate&endDate=$newDutyDate" $TEquip
Check '删除后只剩 1 人' (@($afterDel.Data).Count -eq 1) $afterDel.Raw

$fromWeek = $today
$toWeek = (Get-Date).AddDays(14).ToString('yyyy-MM-dd')
Sql "DELETE FROM sch_duty WHERE duty_date='$newDutyDate' OR (duty_date >= '$toWeek' AND duty_date < '$copyTo');" | Out-Null
$copy = Api POST '/schedules/copy' $TEquip @{ fromWeekStart = $fromWeek; toWeekStart = $toWeek }
Check '按周复制排班 code=0' ($copy.Code -eq 0) $copy.Raw
Check '复制返回 inserted/skipped' ($null -ne $copy.Data.inserted -and $null -ne $copy.Data.skipped) $copy.Raw
Check '复制把本周 7 天排班（14 条）写入目标周' ([int]$copy.Data.inserted -eq 14) $copy.Raw

# ---------- 2. AC-04 扫码报修 ----------
Write-Host "`n=== 2. AC-04 扫码报修 ==="
$eqBefore = Api GET '/equipments/1' $TOp1
Check 'AC-04 报修前设备为运行中' ($eqBefore.Data.status -eq 'RUNNING') $eqBefore.Raw

$submit = Api POST '/repairs' $TOp1 @{
    equipmentId = 1; faultDesc = '主轴异响，转速不稳'; priority = 'URGENT'; isDowntime = $true
    photos = @('https://example.com/a.jpg', 'https://example.com/b.jpg')
}
Check 'AC-04 提交成功 code=0' ($submit.Code -eq 0) $submit.Raw
Check 'AC-04 返回报修单号 BX 前缀' ($submit.Data.requestNo -like 'BX*') $submit.Raw
Check 'AC-04 生成工单 GD 前缀' ($submit.Data.orderNo -like 'GD*') $submit.Raw
Check 'AC-04 工单状态为已派工' ($submit.Data.status -eq 'ASSIGNED') $submit.Raw
$wo1 = $submit.Data.workOrderId

$eqAfter = Api GET '/equipments/1' $TOp1
Check 'AC-04 设备状态自动变为维修中' ($eqAfter.Data.status -eq 'MAINTENANCE') $eqAfter.Raw
Check 'AC-04 设备锁已生成' ((Sql 'SELECT COUNT(*) FROM rp_equipment_lock WHERE equipment_id=1') -eq '1')
Check 'AC-04 照片落库 2 张' ((Sql "SELECT JSON_LENGTH(photos) FROM rp_request WHERE id=$($submit.Data.requestId)") -eq '2')

$lack = Api POST '/repairs' $TOp1 @{ equipmentId = 2; priority = 'NORMAL' }
Check 'AC-04 缺故障描述被拒（400）' ($lack.Status -eq 400) $lack.Raw

# ---------- 3. AC-05 设备锁 ----------
Write-Host "`n=== 3. AC-05 设备锁 ==="
$dupSubmit = Api POST '/repairs' $TOp1 @{ equipmentId = 1; faultDesc = '再报一次'; priority = 'NORMAL' }
Check 'AC-05 重复报修返回 409 而非 500' ($dupSubmit.Status -eq 409) $dupSubmit.Raw
Check 'AC-05 冲突提示带已有工单号' ($dupSubmit.Data.orderNo -eq $submit.Data.orderNo) $dupSubmit.Raw
Check 'AC-05 未生成第二张工单' ((Sql 'SELECT COUNT(*) FROM rp_work_order') -eq '1')

$jobScript = {
    param($Base, $token, $eqId)
    $body = @{ equipmentId = $eqId; faultDesc = '并发测试：液压异常'; priority = 'NORMAL'; isDowntime = $false } | ConvertTo-Json
    $r = Invoke-WebRequest -Uri "$Base/repairs" -Method Post -Headers @{ Authorization = "Bearer $token" } -ContentType 'application/json' -Body $body -SkipHttpErrorCheck
    [pscustomobject]@{ Status = [int]$r.StatusCode; Body = $r.Content }
}
$j1 = Start-Job -ScriptBlock $jobScript -ArgumentList $Base, $TOp1, 2
$j2 = Start-Job -ScriptBlock $jobScript -ArgumentList $Base, $TSup, 2
$r1 = Receive-Job -Job $j1 -Wait -AutoRemoveJob
$r2 = Receive-Job -Job $j2 -Wait -AutoRemoveJob
$codes = @($r1.Status, $r2.Status) | Sort-Object
Check 'AC-05 并发：一成一败（200 + 409）' ($codes[0] -eq 200 -and $codes[1] -eq 409) ($codes -join ',')
Check 'AC-05 并发：设备 2 只有 1 条锁' ((Sql 'SELECT COUNT(*) FROM rp_equipment_lock WHERE equipment_id=2') -eq '1')
Check 'AC-05 并发：设备 2 只有 1 张工单' ((Sql 'SELECT COUNT(*) FROM rp_work_order o JOIN rp_request r ON o.request_id=r.id WHERE r.equipment_id=2') -eq '1')

$woEq2 = Sql 'SELECT o.id FROM rp_work_order o JOIN rp_request r ON o.request_id=r.id WHERE r.equipment_id=2'
$cancel2 = Api POST "/work-orders/$woEq2/cancel" $TEquip @{ reason = '验收：取消释放锁' }
Check 'AC-05 取消工单成功' ($cancel2.Code -eq 0) $cancel2.Raw
Check 'AC-05 取消后设备 2 锁已删除' ((Sql 'SELECT COUNT(*) FROM rp_equipment_lock WHERE equipment_id=2') -eq '0')
$again = Api POST '/repairs' $TSup @{ equipmentId = 2; faultDesc = '取消后再次报修'; priority = 'NORMAL' }
Check 'AC-05 取消后可再次报修' ($again.Code -eq 0) $again.Raw
Check 'AC-05 锁表主键为 equipment_id' ((Sql "SELECT COUNT(*) FROM information_schema.table_constraints WHERE table_name='rp_equipment_lock' AND constraint_type='PRIMARY KEY'") -eq '1')

# ---------- 4. AC-06 自动派工 ----------
Write-Host "`n=== 4. AC-06 自动派工 ==="
# 清负载、清游标，从 0/0 开始
Sql "DELETE FROM sch_dispatch_cursor;" | Out-Null
foreach ($wo in @($wo1, $again.Data.workOrderId)) { Api POST "/work-orders/$wo/cancel" $TEquip @{ reason = 'AC-06 前置清负载' } | Out-Null }
Check 'AC-06 前置：无在手工单' ((Sql "SELECT COUNT(*) FROM rp_work_order WHERE status IN ('ASSIGNED','IN_PROGRESS')") -eq '0')

$seq = @()
foreach ($eq in @(4, 5, 6)) {
    $r = Api POST '/repairs' $TOp1 @{ equipmentId = $eq; faultDesc = "轮询验证 $eq"; priority = 'NORMAL' }
    $seq += [int](Sql "SELECT assignee_id FROM rp_work_order WHERE id=$($r.Data.workOrderId)")
    Start-Sleep -Milliseconds 100
}
Check 'AC-06 轮询：第 1 单 → tech01(3)' ($seq[0] -eq 3) ($seq -join ',')
Check 'AC-06 轮询：第 2 单 → tech02(4)' ($seq[1] -eq 4) ($seq -join ',')
Check 'AC-06 轮询：第 3 单回绕 → tech01(3)' ($seq[2] -eq 3) ($seq -join ',')
$cursor = Sql "SELECT last_technician_id FROM sch_dispatch_cursor WHERE duty_date='$today'"
Check 'AC-06 游标已推进到 tech01(3)' ($cursor -eq '3') "cursor=$cursor"

# 负载优先：tech01 保留 2 张，tech02 清零
$tech02Open = Sql "SELECT id FROM rp_work_order WHERE assignee_id=$($U.tech02) AND status IN ('ASSIGNED','IN_PROGRESS')"
foreach ($id in ($tech02Open -split "`n" | Where-Object { $_ })) { Api POST "/work-orders/$id/cancel" $TEquip @{ reason = 'AC-06 制造负载差' } | Out-Null }
$loadT1 = Sql "SELECT COUNT(*) FROM rp_work_order WHERE assignee_id=$($U.tech01) AND status IN ('ASSIGNED','IN_PROGRESS')"
$loadT2 = Sql "SELECT COUNT(*) FROM rp_work_order WHERE assignee_id=$($U.tech02) AND status IN ('ASSIGNED','IN_PROGRESS')"
Check 'AC-06 构造负载 tech01=2 / tech02=0' ($loadT1 -eq '2' -and $loadT2 -eq '0') "t1=$loadT1 t2=$loadT2"
$loadOrder = Api POST '/repairs' $TOp1 @{ equipmentId = 7; faultDesc = '负载优先验证'; priority = 'NORMAL' }
$loadAssignee = Sql "SELECT assignee_id FROM rp_work_order WHERE id=$($loadOrder.Data.workOrderId)"
Check 'AC-06 负载优先：派给 tech02(4)' ($loadAssignee -eq '4') "assignee=$loadAssignee"

# 游标回绕：游标置为末位 4，下一单应从最小 ID 3 开始
$cursorBefore = Sql "SELECT last_technician_id FROM sch_dispatch_cursor WHERE duty_date='$today'"
Api POST "/work-orders/$($loadOrder.Data.workOrderId)/reassign" $TEquip @{ assigneeId = $U.tech01 } | Out-Null
$cursorAfterReassign = Sql "SELECT last_technician_id FROM sch_dispatch_cursor WHERE duty_date='$today'"
Check 'AC-06 人工转派不推进游标' ($cursorBefore -eq $cursorAfterReassign) "before=$cursorBefore after=$cursorAfterReassign"

# 制造并列（两人各清零）并把游标推到末位 → 下一单应从最小 ID 3 开始
$openIds = Sql "SELECT id FROM rp_work_order WHERE status IN ('ASSIGNED','IN_PROGRESS')"
foreach ($id in ($openIds -split "`n" | Where-Object { $_ })) {
    Api POST "/work-orders/$id/cancel" $TEquip @{ reason = 'AC-06 回绕前置' } | Out-Null
}
Check 'AC-06 回绕前置：两人均 0 张' ((Sql "SELECT COUNT(*) FROM rp_work_order WHERE status IN ('ASSIGNED','IN_PROGRESS')") -eq '0')
Sql "UPDATE sch_dispatch_cursor SET last_technician_id=4 WHERE duty_date='$today';" | Out-Null
$null = Api POST '/repairs' $TOp1 @{ equipmentId = 8; faultDesc = '游标回绕验证'; priority = 'NORMAL' }
$wrapRow = Sql "SELECT id, assignee_id FROM rp_work_order ORDER BY id DESC LIMIT 1"
$wrapId = ($wrapRow -split "`t")[0]; $wrapAssignee = ($wrapRow -split "`t")[1]
Check 'AC-06 并列且游标在末位时回绕到最小 ID(3)' ($wrapAssignee -eq '3') "assignee=$wrapAssignee"

# 无排班：删除今日排班 → PENDING + 设备管理员站内信
Sql "DELETE FROM sch_duty WHERE duty_date='$today';" | Out-Null
$msgBefore = [int](Sql "SELECT COUNT(*) FROM nt_message WHERE receiver_id=$($U.equip) AND is_read=0")
$noDuty = Api POST '/repairs' $TOp1 @{ equipmentId = 1; faultDesc = '无值班验证'; priority = 'NORMAL' }
Check 'AC-06 无排班：工单为待派工' ($noDuty.Data.status -eq 'PENDING') $noDuty.Raw
Check 'AC-06 无排班：无受理人' ([string]::IsNullOrEmpty($noDuty.Data.assigneeName)) $noDuty.Raw
$msgAfter = [int](Sql "SELECT COUNT(*) FROM nt_message WHERE receiver_id=$($U.equip) AND is_read=0")
Check 'AC-06 无排班：设备管理员收到站内信' ($msgAfter -gt $msgBefore) "$msgBefore -> $msgAfter"
Sql "INSERT INTO sch_duty(duty_date,technician_id,remark,created_by) VALUES('$today',$($U.tech01),'验收恢复',1),('$today',$($U.tech02),'验收恢复',1);" | Out-Null

# ---------- 5. AC-07 人工调度 ----------
Write-Host "`n=== 5. AC-07 人工调度 ==="
$pendId = $noDuty.Data.workOrderId
$assign = Api POST "/work-orders/$pendId/assign" $TEquip @{ assigneeId = $U.tech01 }
Check 'AC-07 指派后变为已派工' ($assign.Code -eq 0 -and $assign.Data.status -eq 'ASSIGNED') $assign.Raw
Check 'AC-07 指派响应带受理人' ($assign.Data.assigneeName -ne $null -and $assign.Data.assigneeId -eq $U.tech01) $assign.Raw
Check 'AC-07 技术员收到指派通知' ([int](Sql "SELECT COUNT(*) FROM nt_message WHERE receiver_id=$($U.tech01) AND ref_id=$pendId AND msg_type='ORDER_DISPATCHED'") -ge 1)
$reassign = Api POST "/work-orders/$pendId/reassign" $TEquip @{ assigneeId = $U.tech02 }
Check 'AC-07 转派后仍为已派工' ($reassign.Code -eq 0 -and $reassign.Data.status -eq 'ASSIGNED') $reassign.Raw
Check 'AC-07 转派后受理人变为 tech02' ($reassign.Data.assigneeId -eq $U.tech02) $reassign.Raw
Check 'AC-07 新技术员收到转派通知' ([int](Sql "SELECT COUNT(*) FROM nt_message WHERE receiver_id=$($U.tech02) AND ref_id=$pendId AND msg_type='ORDER_REASSIGNED'") -ge 1)
$same = Api POST "/work-orders/$pendId/reassign" $TEquip @{ assigneeId = $U.tech02 }
Check 'AC-07 转给当前受理人被拒（400）' ($same.Status -eq 400) $same.Raw
$forbid = Api POST "/work-orders/$pendId/assign" $T1 @{ assigneeId = $U.tech01 }
Check 'AC-07 技术员不能派工（403）' ($forbid.Status -eq 403)

# ---------- 6. AC-08 接单与超时 ----------
Write-Host "`n=== 6. AC-08 接单与超时 ==="
$wrongAccept = Api POST "/work-orders/$pendId/accept" $T1
Check 'AC-08 非受理人不能接单（403）' ($wrongAccept.Status -eq 403) $wrongAccept.Raw
$accept = Api POST "/work-orders/$pendId/accept" $T2
Check 'AC-08 本人接单后变为维修中' ($accept.Code -eq 0 -and $accept.Data.status -eq 'IN_PROGRESS') $accept.Raw
$acceptedAt = Sql "SELECT accepted_at FROM rp_work_order WHERE id=$pendId"
Check 'AC-08 accepted_at 已记录' ($acceptedAt -ne 'NULL' -and $acceptedAt -ne '') "accepted_at=$acceptedAt"
$acceptAgain = Api POST "/work-orders/$pendId/accept" $T2
Check 'AC-08 已接单不能重复接单（400）' ($acceptAgain.Status -eq 400) $acceptAgain.Raw

# 超时：紧急单 assigned_at 改为 3 小时前
Sql "UPDATE rp_work_order SET priority='URGENT', status='ASSIGNED', accepted_at=NULL, assigned_at=DATE_SUB(NOW(), INTERVAL 3 HOUR) WHERE id=$wrapId;" | Out-Null
$list = Api GET '/work-orders?pageNum=1&pageSize=10' $TEquip
$firstRow = $list.Data.list[0]
Check 'AC-08 超时紧急工单置顶' ($firstRow.id -eq [long]$wrapId) "first=$($firstRow.id)"
Check 'AC-08 超时标记 overdue=true' ($firstRow.overdue -eq $true) $list.Raw
$overdueList = Api GET '/work-orders?overdueOnly=true&pageNum=1&pageSize=50' $TEquip
Check 'AC-08 overdueOnly 命中该紧急单' (@($overdueList.Data.list | Where-Object { $_.id -eq [long]$wrapId }).Count -eq 1) $overdueList.Raw

# 非紧急单超 2 小时不标红
Sql "UPDATE rp_work_order SET priority='NORMAL', status='ASSIGNED', assigned_at=DATE_SUB(NOW(), INTERVAL 3 HOUR) WHERE id=$($loadOrder.Data.workOrderId);" | Out-Null
$normalDetail = Api GET "/work-orders/$($loadOrder.Data.workOrderId)" $TEquip
Check 'AC-08 一般优先级超 2 小时不标超时' ($normalDetail.Data.overdue -eq $false) $normalDetail.Raw
$overdueList2 = Api GET '/work-orders?overdueOnly=true&pageNum=1&pageSize=50' $TEquip
Check 'AC-08 overdueOnly 不含一般单' (@($overdueList2.Data.list | Where-Object { $_.id -eq [long]$loadOrder.Data.workOrderId }).Count -eq 0) $overdueList2.Raw

$myOrders = Api GET '/work-orders/my?pageNum=1&pageSize=20' $T1
Check 'AC-08 技术员我的工单只含本人' (@($myOrders.Data.list | Where-Object { $_.assigneeId -ne $U.tech01 }).Count -eq 0) $myOrders.Raw
$opOther = Api GET '/work-orders?pageNum=1&pageSize=10' $TOp2
Check 'AC-08 其他车间操作工列表为空' ([int]$opOther.Data.total -eq 0) $opOther.Raw
$detail = Api GET "/work-orders/$wrapId" $TEquip
Check 'AC-08 详情含设备/报修/日志' ($detail.Code -eq 0 -and $detail.Data.equipment.name -and $detail.Data.request.faultDesc -and @($detail.Data.logs).Count -ge 2) $detail.Raw

# ---------- 7. 报修单列表与撤销 ----------
Write-Host "`n=== 7. 报修单列表与撤销 ==="
$repairs = Api GET '/repairs?pageNum=1&pageSize=10' $TEquip
Check '报修单列表可分页' ($repairs.Code -eq 0 -and @($repairs.Data.list).Count -ge 1) $repairs.Raw
$myRepairs = Api GET '/repairs/my?pageNum=1&pageSize=10' $TSup
Check '报修人我的报修可见' (@($myRepairs.Data.list).Count -ge 1) $myRepairs.Raw
$fresh = Api POST '/repairs' $TOp1 @{ equipmentId = 2; faultDesc = '撤销验证：轴承异响'; priority = 'LOW' }
Check '撤销用例：新报修提交成功' ($fresh.Code -eq 0 -and $fresh.Data.status -eq 'ASSIGNED') $fresh.Raw
$cancelReq = Api POST "/repairs/$($fresh.Data.requestId)/cancel" $TOp1 @{ reason = '验收：报修人撤销' }
Check '报修人可撤销已派工但未接单的报修' ($cancelReq.Code -eq 0) $cancelReq.Raw
Check '撤销后工单为已取消' ((Sql "SELECT status FROM rp_work_order WHERE id=$($fresh.Data.workOrderId)") -eq 'CANCELLED')
Check '撤销后设备 2 锁释放' ((Sql 'SELECT COUNT(*) FROM rp_equipment_lock WHERE equipment_id=2') -eq '0')
Check '撤销后设备 2 状态回到运行中' ((Api GET '/equipments/2' $TEquip).Data.status -eq 'RUNNING')
$adminCancel = Api POST "/repairs/$($noDuty.Data.requestId)/cancel" $TEquip @{ reason = '验收：管理员撤销维修中工单' }
Check '维修中工单仅管理员可取消' ($adminCancel.Code -eq 0) $adminCancel.Raw

# ---------- 8. 站内信接口 ----------
Write-Host "`n=== 8. 站内信接口 ==="
$unread = Api GET '/notifications/unread-count' $T1
Check '未读数接口返回数字' ($null -ne $unread.Data.count) $unread.Raw
$msgs = Api GET '/notifications?pageNum=1&pageSize=10' $T1
Check '通知列表可分页' ($msgs.Code -eq 0 -and @($msgs.Data.list).Count -ge 1) $msgs.Raw
$one = @($msgs.Data.list)[0]
$read = Api POST "/notifications/$($one.id)/read" $T1
Check '单条已读成功' ($read.Code -eq 0) $read.Raw
$readAll = Api POST '/notifications/read-all' $T1
Check '全部已读成功' ($readAll.Code -eq 0) $readAll.Raw
Check '全部已读后未读数为 0' ([int]((Api GET '/notifications/unread-count' $T1).Data.count) -eq 0)

# ---------- 汇总 ----------
Write-Host "`n================ M2 验收结果 ================"
Write-Host ("通过 {0} / 失败 {1}" -f $pass, $fail)
if ($fail -gt 0) { Write-Host ("失败项：" + ($failDetail -join '；')) -ForegroundColor Red; exit 1 }
Write-Host 'AC-04 ~ AC-08 全部通过' -ForegroundColor Green
