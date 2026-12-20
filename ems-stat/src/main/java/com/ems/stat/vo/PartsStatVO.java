package com.ems.stat.vo;

import java.math.BigDecimal;
import java.util.List;

/**
 * 备件消耗响应体（《03》§10）：rows 为按备件聚合的消耗量，summary 为合计与缺件工单数。
 * 工单成本仅统计领用金额，不含人工成本（6.15）。
 */
public record PartsStatVO(PartsSummaryVO summary, List<PartsRowVO> rows) {

    public record PartsSummaryVO(Integer totalQuantity, BigDecimal totalAmount, Integer shortageOrderCount) {
    }
}
