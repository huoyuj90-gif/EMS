package com.ems.stat.vo;

import java.math.BigDecimal;

/**
 * 人员工作量行（《03》§10 / 6.15）：接单数、完成数、关闭数均按各自时间戳落在统计期内统计，
 * 驳回次数与工时取统计期内发生的工单。
 */
public record WorkloadRowVO(
        Long userId,
        String userName,
        Integer acceptedCount,
        Integer completedCount,
        Integer closedCount,
        Integer rejectCount,
        BigDecimal workHours
) {
}
