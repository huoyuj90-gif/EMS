package com.ems.stat.vo;

import java.math.BigDecimal;

/**
 * 故障分析明细行（《03》§10）。维度由 dimension 决定：设备 / 分类 / 车间。
 */
public record FaultRowVO(
        Long dimensionId,
        String dimensionName,
        String dimensionCode,
        Integer faultCount,
        BigDecimal faultRate,
        Integer downtimeMinutes,
        BigDecimal mtbfHours,
        BigDecimal mttrHours,
        BigDecimal responseHours
) {
}
