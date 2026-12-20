package com.ems.equipment.vo;

/**
 * 设备当前活动工单摘要（《03》4.2 的 activeOrder）。
 * 由 ems-repair 通过 {@link com.ems.equipment.spi.ActiveOrderProvider} 提供，设备模块不直连工单表。
 */
public record ActiveOrderBrief(
        Long id,
        String orderNo,
        String status,
        String statusLabel,
        String priority,
        String priorityLabel,
        String reporterName,
        String faultDesc,
        String createdAt,
        String assigneeName
) {
}
