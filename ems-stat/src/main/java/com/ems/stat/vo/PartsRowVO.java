package com.ems.stat.vo;

import java.math.BigDecimal;

/** 备件消耗行（按备件聚合）。 */
public record PartsRowVO(
        Long partId,
        String partNo,
        String partName,
        String spec,
        String unit,
        Integer quantity,
        BigDecimal amount
) {
}
