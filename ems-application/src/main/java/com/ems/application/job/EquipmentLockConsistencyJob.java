package com.ems.application.job;

import com.ems.equipment.service.EquipmentStatusService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.List;

/**
 * 设备锁一致性巡检（《02》§5 三条 SQL / 《04》§10 / T53 / AC-16）。
 * <ol>
 *   <li>终态工单（CLOSED/CANCELLED）仍占锁 → 删除锁；</li>
 *   <li>活动工单（PENDING/ASSIGNED/IN_PROGRESS/WAITING_CONFIRM）无锁 → 补锁；</li>
 *   <li>设备状态与活动停机工单不符 → 按 I2' 重算（STOPPED/SCRAPPED 不动）。</li>
 * </ol>
 * 巡检只修「锁」和「设备状态」，<b>绝不修改工单状态</b>——工单状态机只能由业务动作驱动。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class EquipmentLockConsistencyJob {

    private static final String ACTIVE = "('PENDING','ASSIGNED','IN_PROGRESS','WAITING_CONFIRM')";

    private final JdbcTemplate jdbcTemplate;
    private final EquipmentStatusService equipmentStatusService;

    /** 巡检结果，便于运维入口直接返回给验收脚本。 */
    public record LockCheckResult(int redundantLocks, int missingLocks, int statusMismatches, List<String> details) {
    }

    /** 每日 00:10 全量巡检（《04》§10）。 */
    @Scheduled(cron = "0 10 0 * * *")
    public LockCheckResult check() {
        return runCheck();
    }

    @Transactional
    public LockCheckResult runCheck() {
        List<String> details = new ArrayList<>();
        int redundant = removeRedundantLocks(details);
        int missing = insertMissingLocks(details);
        int mismatched = fixEquipmentStatus(details);
        if (redundant + missing + mismatched == 0) {
            log.info("[lock-check] 设备锁与设备状态一致，无异常");
        } else {
            // WARN 级日志即《04》§10 要求的告警出口，便于 ELK/日志告警规则抓取
            log.warn("[lock-check] 巡检发现并修复异常：多余锁 {} 条、缺失锁 {} 条、设备状态不符 {} 台",
                    redundant, missing, mismatched);
        }
        return new LockCheckResult(redundant, missing, mismatched, details);
    }

    private int removeRedundantLocks(List<String> details) {
        List<LockRow> rows = jdbcTemplate.query("""
                SELECT l.equipment_id, l.work_order_id, w.status
                FROM rp_equipment_lock l
                JOIN rp_work_order w ON w.id = l.work_order_id
                WHERE w.status IN ('CLOSED','CANCELLED')
                """, (rs, i) -> new LockRow(rs.getLong("equipment_id"), rs.getLong("work_order_id"),
                rs.getString("status")));
        for (LockRow row : rows) {
            jdbcTemplate.update("DELETE FROM rp_equipment_lock WHERE equipment_id = ?", row.equipmentId());
            details.add("删除终态工单占用的锁：equipment=" + row.equipmentId()
                    + " workOrder=" + row.workOrderId() + " status=" + row.status());
            log.warn("[lock-check] 终态工单仍占锁已清理：equipment={} workOrder={} status={}",
                    row.equipmentId(), row.workOrderId(), row.status());
        }
        return rows.size();
    }

    private int insertMissingLocks(List<String> details) {
        List<MissingLockRow> rows = jdbcTemplate.query("""
                SELECT w.id AS work_order_id, w.equipment_id,
                       COALESCE(w.assignee_id, r.reporter_id, 1) AS operator_id
                FROM rp_work_order w
                LEFT JOIN rp_request r ON r.id = w.request_id
                LEFT JOIN rp_equipment_lock l ON l.equipment_id = w.equipment_id
                WHERE w.status IN ('PENDING','ASSIGNED','IN_PROGRESS','WAITING_CONFIRM')
                  AND l.equipment_id IS NULL
                ORDER BY w.id
                """, (rs, i) -> new MissingLockRow(rs.getLong("equipment_id"), rs.getLong("work_order_id"),
                rs.getLong("operator_id")));
        int fixed = 0;
        for (MissingLockRow row : rows) {
            try {
                jdbcTemplate.update("""
                        INSERT INTO rp_equipment_lock (equipment_id, work_order_id, locked_at, locked_by)
                        VALUES (?, ?, NOW(), ?)
                        """, row.equipmentId(), row.workOrderId(), row.operatorId());
                fixed++;
                details.add("补锁：equipment=" + row.equipmentId() + " workOrder=" + row.workOrderId());
                log.warn("[lock-check] 活动工单缺锁已补齐：equipment={} workOrder={}",
                        row.equipmentId(), row.workOrderId());
            } catch (RuntimeException ex) {
                // 同一设备已有其它锁（一设备一活动工单）时跳过，交由人工核对工单归属
                log.warn("[lock-check] 补锁失败（设备已被其它工单占用）：equipment={} workOrder={} cause={}",
                        row.equipmentId(), row.workOrderId(), ex.getMessage());
            }
        }
        return fixed;
    }

    private int fixEquipmentStatus(List<String> details) {
        List<StatusRow> rows = jdbcTemplate.query("""
                SELECT e.id, e.status,
                       CASE WHEN e.manual_maintenance = 1 OR EXISTS (
                                SELECT 1 FROM rp_work_order w
                                JOIN rp_request r ON r.id = w.request_id
                                WHERE w.equipment_id = e.id AND w.status IN ('PENDING','ASSIGNED','IN_PROGRESS','WAITING_CONFIRM')
                                  AND r.is_downtime = 1) THEN 'MAINTENANCE' ELSE 'RUNNING' END AS expected
                FROM eq_equipment e
                WHERE e.deleted = 0 AND e.status NOT IN ('STOPPED','SCRAPPED')
                """, (rs, i) -> new StatusRow(rs.getLong("id"), rs.getString("status"), rs.getString("expected")));
        int fixed = 0;
        for (StatusRow row : rows) {
            if (row.expected().equals(row.actual())) {
                continue;
            }
            equipmentStatusService.recalc(row.equipmentId());
            fixed++;
            details.add("设备状态重算：equipment=" + row.equipmentId()
                    + " " + row.actual() + " -> " + row.expected());
            log.warn("[lock-check] 设备状态与活动停机工单不符已修复：equipment={} {} -> {}",
                    row.equipmentId(), row.actual(), row.expected());
        }
        return fixed;
    }

    private record LockRow(long equipmentId, long workOrderId, String status) {
    }

    private record MissingLockRow(long equipmentId, long workOrderId, long operatorId) {
    }

    private record StatusRow(long equipmentId, String actual, String expected) {
    }
}
