package com.ems.spare.vo;

import lombok.Builder;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 备件台账行。
 */
@Data
@Builder
public class PartVO {

    private Long id;
    private String partNo;
    private String name;
    private String spec;
    private String unit;
    private BigDecimal price;
    private Integer stockQty;
    private Integer safetyStock;
    /** stockQty <= safetyStock */
    private boolean lowStock;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
