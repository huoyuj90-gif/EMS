package com.ems.application.job;

import com.ems.repair.service.NotifyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;

/**
 * 缺件汇总（《04》§10 / T54 / AC-17）。
 * <p>
 * 每日 09:00 汇总「昨日登记缺件」的工单，按工单去重后<b>只发一条</b>站内信给全体设备管理员，
 * 而不是每张工单发一条，避免管理员被刷屏。当日已发过则直接跳过（可手动重复触发验收而不重复发信）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class ShortageSummaryJob {

    private static final String MSG_TYPE = "SHORTAGE_MARKED";

    private final JdbcTemplate jdbcTemplate;
    private final NotifyService notifyService;

    public record ShortageSummaryResult(int orderCount, boolean sent, List<String> orderNos) {
    }

    /** 每日 09:00 发送昨日缺件汇总。 */
    @Scheduled(cron = "0 0 9 * * *")
    public ShortageSummaryResult summaryYesterday() {
        LocalDate yesterday = LocalDate.now().minusDays(1);
        List<OrderRow> rows = jdbcTemplate.query("""
                SELECT DISTINCT w.id, w.order_no, e.name AS equipment_name
                FROM rp_work_order_log l
                JOIN rp_work_order w ON w.id = l.work_order_id
                LEFT JOIN eq_equipment e ON e.id = w.equipment_id
                WHERE l.action = 'SHORTAGE'
                  AND l.created_at >= ? AND l.created_at < ?
                ORDER BY w.order_no
                """, (rs, i) -> new OrderRow(rs.getLong("id"), rs.getString("order_no"),
                rs.getString("equipment_name")), yesterday.atStartOfDay(), LocalDate.now().atStartOfDay());

        List<String> orderNos = rows.stream().map(OrderRow::orderNo).toList();
        if (rows.isEmpty()) {
            log.info("[shortage-summary] {} 无缺件登记，本次不发信", yesterday);
            return new ShortageSummaryResult(0, false, List.of());
        }
        Integer already = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM nt_message
                WHERE msg_type = ? AND created_at >= ? AND created_at < ?
                """, Integer.class, MSG_TYPE, LocalDate.now().atStartOfDay(), LocalDate.now().plusDays(1).atStartOfDay());
        if (already != null && already > 0) {
            log.info("[shortage-summary] 今日已发送过缺件汇总，跳过（{} 张工单）", rows.size());
            return new ShortageSummaryResult(rows.size(), false, orderNos);
        }

        StringBuilder content = new StringBuilder("昨日共有 ").append(rows.size()).append(" 张工单登记缺件：");
        int limit = Math.min(rows.size(), 10);
        for (int i = 0; i < limit; i++) {
            OrderRow row = rows.get(i);
            content.append("\n").append(row.orderNo()).append(" · ").append(row.equipmentName());
        }
        if (rows.size() > limit) {
            content.append("\n… 其余 ").append(rows.size() - limit).append(" 张请在工单列表按缺件筛选");
        }
        notifyService.sendToEquipManagers(MSG_TYPE, "昨日缺件汇总（" + rows.size() + " 张）",
                content.toString(), "SHORTAGE_SUMMARY", null);
        log.info("[shortage-summary] 已发送汇总：{} 张工单", rows.size());
        return new ShortageSummaryResult(rows.size(), true, orderNos);
    }

    private record OrderRow(long id, String orderNo, String equipmentName) {
    }
}
