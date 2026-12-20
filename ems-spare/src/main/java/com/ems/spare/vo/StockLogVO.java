package com.ems.spare.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 库存流水行。
 */
@Data
@Builder
public class StockLogVO {

    private Long id;
    private Long partId;
    private String partName;
    private String changeType;
    private String changeTypeLabel;
    private Integer quantity;
    private Integer beforeQty;
    private Integer afterQty;
    private Long refId;
    private Long operatorId;
    private String operatorName;
    private String remark;
    private LocalDateTime createdAt;
}
