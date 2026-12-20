package com.ems.spare.vo;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 领用记录行（列表 / 工单详情领用区共用）。
 */
@Data
@Builder
public class UsageVO {

    private Long id;
    private Long workOrderId;
    private String workOrderNo;
    private Long partId;
    private String partNo;
    private String partName;
    private String spec;
    private String unit;
    private Integer quantity;
    private BigDecimal unitPrice;
    private BigDecimal amount;
    private Long usedBy;
    private String usedByName;
    private LocalDateTime usedAt;
}
