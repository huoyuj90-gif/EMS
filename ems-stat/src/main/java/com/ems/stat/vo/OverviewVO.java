package com.ems.stat.vo;

/**
 * 首页概览（《03》§10 / 6.16）：待办口径与 M2/M3 一致，故障次数固定取最近 30 天已关闭故障工单。
 */
public record OverviewVO(
        int equipmentTotal,
        int equipmentMaintenance,
        int activeOrderCount,
        int todayNewOrderCount,
        int waitingConfirmCount,
        int monthClosedCount,
        int faultCount30d,
        int lowStockPartCount
) {
}
