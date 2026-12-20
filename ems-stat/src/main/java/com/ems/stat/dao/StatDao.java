package com.ems.stat.dao;

import com.ems.stat.vo.OverviewVO;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * 统计只读查询（《04》§11 三组 SQL 模板的落地实现）。
 * <p>
 * 统计期一律按左闭右开区间 [start 00:00, end+1 00:00) 过滤，避免 {end} 当天的数据被漏掉。
 * 除零判断与单位换算放在 {@code StatServiceImpl}，本类只返回原始计数与秒数。
 */
@Repository
@RequiredArgsConstructor
public class StatDao {

    private final JdbcTemplate jdbcTemplate;

    /** 维度聚合的原始行：eqCount 为该维度下设备台数（设备维度恒为 1）。 */
    public record FaultRaw(long dimId, String name, String code, long eqCount, long faultCount,
                           long downtimeMinutes, long repairSeconds, long responseSeconds) {
    }

    public record WorkloadRaw(long userId, String userName, long accepted, long completed, long closed,
                              long rejected, BigDecimal workHours) {
    }

    public record PartsRaw(long partId, String partNo, String partName, String spec, String unit,
                           long quantity, BigDecimal amount) {
    }

    // ------------------------------------------------------------------ 故障

    public List<FaultRaw> faultByEquipment(LocalDate start, LocalDate end, Long deptId, Long categoryId) {
        StringBuilder sql = new StringBuilder("""
                SELECT e.id AS dim_id, e.name AS dim_name, e.code AS dim_code, 1 AS eq_count,
                       COUNT(w.id) AS fault_count,
                       COALESCE(SUM(w.downtime_minutes), 0) AS downtime_minutes,
                       COALESCE(SUM(TIMESTAMPDIFF(SECOND, w.accepted_at, w.completed_at)), 0) AS repair_seconds,
                       COALESCE(SUM(TIMESTAMPDIFF(SECOND, w.assigned_at, w.accepted_at)), 0) AS response_seconds
                FROM eq_equipment e
                LEFT JOIN rp_work_order w ON w.equipment_id = e.id
                     AND w.order_type = 'FAULT' AND w.status = 'CLOSED'
                     AND w.closed_at >= ? AND w.closed_at < ?
                WHERE e.deleted = 0
                """);
        List<Object> args = new ArrayList<>(List.of(start.atStartOfDay(), end.plusDays(1).atStartOfDay()));
        if (deptId != null) {
            sql.append(" AND e.dept_id = ?");
            args.add(deptId);
        }
        if (categoryId != null) {
            sql.append(" AND e.category_id = ?");
            args.add(categoryId);
        }
        sql.append(" GROUP BY e.id, e.name, e.code ORDER BY fault_count DESC, e.code ASC");
        return jdbcTemplate.query(sql.toString(), (rs, i) -> new FaultRaw(
                rs.getLong("dim_id"), rs.getString("dim_name"), rs.getString("dim_code"), rs.getLong("eq_count"),
                rs.getLong("fault_count"), rs.getLong("downtime_minutes"),
                rs.getLong("repair_seconds"), rs.getLong("response_seconds")), args.toArray());
    }

    public List<FaultRaw> faultByCategory(LocalDate start, LocalDate end, Long deptId, Long categoryId) {
        return aggregateByMaster("eq_category", "c", start, end, deptId, categoryId);
    }

    public List<FaultRaw> faultByDept(LocalDate start, LocalDate end, Long deptId, Long categoryId) {
        return aggregateByMaster("sys_department", "d", start, end, deptId, categoryId);
    }

    /**
     * 分类/车间维度：先按设备算好故障次数与停机分钟，再汇总到主数据维度，
     * 因此「运行时长 = 设备台数 × 统计期时长 − 该维度累计停机」可直接得出（6.15）。
     */
    private List<FaultRaw> aggregateByMaster(String masterTable, String alias, LocalDate start, LocalDate end,
                                             Long deptId, Long categoryId) {
        String fk = "eq_category".equals(masterTable) ? "category_id" : "dept_id";
        StringBuilder sql = new StringBuilder("""
                SELECT %1$s.id AS dim_id, %1$s.name AS dim_name, %1$s.code AS dim_code,
                       COUNT(DISTINCT e.id) AS eq_count,
                       COUNT(w.id) AS fault_count,
                       COALESCE(SUM(w.downtime_minutes), 0) AS downtime_minutes,
                       COALESCE(SUM(TIMESTAMPDIFF(SECOND, w.accepted_at, w.completed_at)), 0) AS repair_seconds,
                       COALESCE(SUM(TIMESTAMPDIFF(SECOND, w.assigned_at, w.accepted_at)), 0) AS response_seconds
                FROM %2$s %1$s
                LEFT JOIN eq_equipment e ON e.%3$s = %1$s.id AND e.deleted = 0
                LEFT JOIN rp_work_order w ON w.equipment_id = e.id
                     AND w.order_type = 'FAULT' AND w.status = 'CLOSED'
                     AND w.closed_at >= ? AND w.closed_at < ?
                WHERE 1 = 1
                """.formatted(alias, masterTable, fk));
        List<Object> args = new ArrayList<>(List.of(start.atStartOfDay(), end.plusDays(1).atStartOfDay()));
        if (deptId != null) {
            if ("sys_department".equals(masterTable)) {
                sql.append(" AND ").append(alias).append(".id = ?");
            } else {
                sql.append(" AND e.dept_id = ?");
            }
            args.add(deptId);
        }
        if (categoryId != null) {
            if ("eq_category".equals(masterTable)) {
                sql.append(" AND ").append(alias).append(".id = ?");
            } else {
                sql.append(" AND e.category_id = ?");
            }
            args.add(categoryId);
        }
        sql.append(" GROUP BY ").append(alias).append(".id, ").append(alias).append(".name, ")
                .append(alias).append(".code ORDER BY fault_count DESC, ").append(alias).append(".code ASC");
        // 车间/分类维度下没有设备的空行不参与统计（例如维修班组、临时测试车间）
        return jdbcTemplate.query(sql.toString(), (rs, i) -> new FaultRaw(
                        rs.getLong("dim_id"), rs.getString("dim_name"), rs.getString("dim_code"), rs.getLong("eq_count"),
                        rs.getLong("fault_count"), rs.getLong("downtime_minutes"),
                        rs.getLong("repair_seconds"), rs.getLong("response_seconds")), args.toArray())
                .stream().filter(row -> row.eqCount() > 0).toList();
    }

    // ------------------------------------------------------------------ 工作量

    public List<WorkloadRaw> workload(LocalDate start, LocalDate end, Long deptId, Long onlyUserId) {
        LocalDateTime from = start.atStartOfDay();
        LocalDateTime to = end.plusDays(1).atStartOfDay();
        StringBuilder sql = new StringBuilder("""
                SELECT u.id AS user_id, u.real_name AS user_name,
                       SUM(CASE WHEN w.assigned_at >= ? AND w.assigned_at < ? THEN 1 ELSE 0 END) AS accepted_count,
                       SUM(CASE WHEN w.completed_at >= ? AND w.completed_at < ? THEN 1 ELSE 0 END) AS completed_count,
                       SUM(CASE WHEN w.closed_at >= ? AND w.closed_at < ? THEN 1 ELSE 0 END) AS closed_count,
                       COALESCE(SUM(CASE WHEN w.assigned_at >= ? AND w.assigned_at < ? THEN w.reject_count ELSE 0 END), 0) AS reject_count,
                       COALESCE(SUM(CASE WHEN w.completed_at >= ? AND w.completed_at < ? THEN w.work_hours ELSE 0 END), 0) AS work_hours
                FROM rp_work_order w
                JOIN sys_user u ON u.id = w.assignee_id
                WHERE w.assignee_id IS NOT NULL
                  AND (w.assigned_at >= ? AND w.assigned_at < ?
                       OR w.completed_at >= ? AND w.completed_at < ?
                       OR w.closed_at >= ? AND w.closed_at < ?)
                """);
        List<Object> args = new ArrayList<>();
        for (int i = 0; i < 5; i++) {
            args.add(from);
            args.add(to);
        }
        args.add(from);
        args.add(to);
        args.add(from);
        args.add(to);
        args.add(from);
        args.add(to);
        if (deptId != null) {
            sql.append(" AND w.dept_id = ?");
            args.add(deptId);
        }
        if (onlyUserId != null) {
            sql.append(" AND u.id = ?");
            args.add(onlyUserId);
        }
        sql.append(" GROUP BY u.id, u.real_name ORDER BY accepted_count DESC, u.id ASC");
        return jdbcTemplate.query(sql.toString(), (rs, i) -> new WorkloadRaw(
                rs.getLong("user_id"), rs.getString("user_name"),
                rs.getLong("accepted_count"), rs.getLong("completed_count"), rs.getLong("closed_count"),
                rs.getLong("reject_count"), rs.getBigDecimal("work_hours")), args.toArray());
    }

    // ------------------------------------------------------------------ 备件

    public List<PartsRaw> parts(LocalDate start, LocalDate end, Long deptId, Long categoryId) {
        StringBuilder sql = new StringBuilder("""
                SELECT p.id AS part_id, p.part_no, p.name AS part_name, p.spec, p.unit,
                       SUM(u.quantity) AS quantity, COALESCE(SUM(u.amount), 0) AS amount
                FROM sp_usage u
                JOIN sp_part p ON p.id = u.part_id
                LEFT JOIN rp_work_order w ON w.id = u.work_order_id
                LEFT JOIN eq_equipment e ON e.id = w.equipment_id
                WHERE u.used_at >= ? AND u.used_at < ?
                """);
        List<Object> args = new ArrayList<>(List.of(start.atStartOfDay(), end.plusDays(1).atStartOfDay()));
        if (deptId != null) {
            sql.append(" AND w.dept_id = ?");
            args.add(deptId);
        }
        if (categoryId != null) {
            sql.append(" AND e.category_id = ?");
            args.add(categoryId);
        }
        sql.append(" GROUP BY p.id, p.part_no, p.name, p.spec, p.unit ORDER BY amount DESC, p.part_no ASC");
        return jdbcTemplate.query(sql.toString(), (rs, i) -> new PartsRaw(
                rs.getLong("part_id"), rs.getString("part_no"), rs.getString("part_name"),
                rs.getString("spec"), rs.getString("unit"), rs.getLong("quantity"),
                rs.getBigDecimal("amount")), args.toArray());
    }

    /** 缺件工单数：统计期内关闭且 shortage_flag=1。 */
    public int shortageOrderCount(LocalDate start, LocalDate end, Long deptId, Long categoryId) {
        StringBuilder sql = new StringBuilder("""
                SELECT COUNT(DISTINCT w.id)
                FROM rp_work_order w
                LEFT JOIN eq_equipment e ON e.id = w.equipment_id
                WHERE w.shortage_flag = 1 AND w.status = 'CLOSED'
                  AND w.closed_at >= ? AND w.closed_at < ?
                """);
        List<Object> args = new ArrayList<>(List.of(start.atStartOfDay(), end.plusDays(1).atStartOfDay()));
        if (deptId != null) {
            sql.append(" AND w.dept_id = ?");
            args.add(deptId);
        }
        if (categoryId != null) {
            sql.append(" AND e.category_id = ?");
            args.add(categoryId);
        }
        Integer count = jdbcTemplate.queryForObject(sql.toString(), Integer.class, args.toArray());
        return count == null ? 0 : count;
    }

    // ------------------------------------------------------------------ 概览

    public OverviewVO overview() {
        int equipmentTotal = count("SELECT COUNT(*) FROM eq_equipment WHERE deleted = 0");
        int maintenance = count("SELECT COUNT(*) FROM eq_equipment WHERE deleted = 0 AND status = 'MAINTENANCE'");
        int active = count("""
                SELECT COUNT(*) FROM rp_work_order
                WHERE status IN ('PENDING','ASSIGNED','IN_PROGRESS','WAITING_CONFIRM')
                """);
        int today = count("SELECT COUNT(*) FROM rp_work_order WHERE created_at >= CURDATE()");
        int waiting = count("SELECT COUNT(*) FROM rp_work_order WHERE status = 'WAITING_CONFIRM'");
        int monthClosed = count("""
                SELECT COUNT(*) FROM rp_work_order
                WHERE status = 'CLOSED' AND closed_at >= DATE_FORMAT(CURDATE(), '%Y-%m-01')
                """);
        int fault30 = count("""
                SELECT COUNT(*) FROM rp_work_order
                WHERE order_type = 'FAULT' AND status = 'CLOSED'
                  AND closed_at >= DATE_SUB(CURDATE(), INTERVAL 30 DAY)
                """);
        int lowStock = count("SELECT COUNT(*) FROM sp_part WHERE deleted = 0 AND stock_qty <= safety_stock");
        return new OverviewVO(equipmentTotal, maintenance, active, today, waiting, monthClosed, fault30, lowStock);
    }

    private int count(String sql) {
        Integer value = jdbcTemplate.queryForObject(sql, Integer.class);
        return value == null ? 0 : value;
    }
}
