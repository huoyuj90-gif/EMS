package com.ems.application.integration;

import com.ems.common.enums.Priority;
import com.ems.common.enums.WorkOrderStatus;
import com.ems.equipment.spi.ActiveOrderProvider;
import com.ems.equipment.vo.ActiveOrderBrief;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 设备活动工单查询的 JDBC 实现。
 * <p>
 * 放在 ems-application（能同时看到 equipment 与 repair 表），避免 equipment → repair 的反向依赖。
 * M2 的 ems-repair 落地后可改为由工单域提供同名 Bean，本实现即可移除。
 */
@Repository
@RequiredArgsConstructor
public class JdbcActiveOrderProvider implements ActiveOrderProvider {

    private static final DateTimeFormatter TS = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final String ACTIVE_STATUS = "('PENDING','ASSIGNED','IN_PROGRESS','WAITING_CONFIRM')";

    private final JdbcTemplate jdbcTemplate;

    @Override
    public ActiveOrderBrief findActive(Long equipmentId) {
        String sql = """
                SELECT w.id, w.order_no, w.status, w.priority, w.created_at,
                       r.fault_desc, ru.real_name AS reporter_name, au.real_name AS assignee_name
                FROM rp_work_order w
                LEFT JOIN rp_request r ON r.id = w.request_id
                LEFT JOIN sys_user ru ON ru.id = r.reporter_id
                LEFT JOIN sys_user au ON au.id = w.assignee_id
                WHERE w.equipment_id = ? AND w.status IN ('PENDING','ASSIGNED','IN_PROGRESS','WAITING_CONFIRM')
                ORDER BY w.id DESC
                LIMIT 1
                """;
        List<ActiveOrderBrief> rows = jdbcTemplate.query(sql, (rs, rowNum) -> {
            String status = rs.getString("status");
            String priority = rs.getString("priority");
            Timestamp createdAt = rs.getTimestamp("created_at");
            return new ActiveOrderBrief(
                    rs.getLong("id"),
                    rs.getString("order_no"),
                    status,
                    labelOfStatus(status),
                    priority,
                    labelOfPriority(priority),
                    rs.getString("reporter_name"),
                    rs.getString("fault_desc"),
                    createdAt == null ? null : createdAt.toLocalDateTime().format(TS),
                    rs.getString("assignee_name"));
        }, equipmentId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    @Override
    public boolean hasActive(Long equipmentId) {
        Integer count = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM rp_work_order WHERE equipment_id = ? AND status IN " + ACTIVE_STATUS,
                Integer.class, equipmentId);
        return count != null && count > 0;
    }

    @Override
    public boolean hasActiveDowntime(Long equipmentId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM rp_work_order w
                JOIN rp_request r ON r.id = w.request_id
                WHERE w.equipment_id = ? AND w.status IN ('PENDING','ASSIGNED','IN_PROGRESS','WAITING_CONFIRM')
                  AND r.is_downtime = 1
                """, Integer.class, equipmentId);
        return count != null && count > 0;
    }

    private String labelOfStatus(String code) {
        for (WorkOrderStatus status : WorkOrderStatus.values()) {
            if (status.name().equals(code)) {
                return status.getLabel();
            }
        }
        return code;
    }

    private String labelOfPriority(String code) {
        for (Priority priority : Priority.values()) {
            if (priority.name().equals(code)) {
                return priority.getLabel();
            }
        }
        return code;
    }
}
