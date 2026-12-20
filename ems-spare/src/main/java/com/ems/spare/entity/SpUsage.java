package com.ems.spare.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 备件领用记录（sp_usage）。unit_price 为领用时快照，事后改价不影响历史金额。
 */
@Data
@TableName("sp_usage")
public class SpUsage {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long workOrderId;

    private Long partId;

    private Integer quantity;

    private BigDecimal unitPrice;

    /** amount = quantity * unit_price */
    private BigDecimal amount;

    private Long usedBy;

    private LocalDateTime usedAt;

    private LocalDateTime createdAt;
}
