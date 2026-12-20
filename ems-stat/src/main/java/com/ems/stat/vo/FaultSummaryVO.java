package com.ems.stat.vo;

import java.math.BigDecimal;

/**
 * 故障分析汇总卡（《03》§10 / 《05》§3.9）：故障次数、故障率、累计停机、MTBF、MTTR、响应时长。
 * 统计期内无故障工单时，故障率/MTBF/MTTR/响应时长均为 {@code null}（前端显示「—」），而不是 0。
 */
public record FaultSummaryVO(
        Integer faultCount,
        Integer equipmentCount,
        BigDecimal faultRate,
        Integer totalDowntimeMinutes,
        BigDecimal mttrHours,
        BigDecimal mtbfHours,
        BigDecimal responseHours
) {
}
