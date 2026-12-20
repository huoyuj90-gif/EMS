package com.ems.spare.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 库存流水（sp_stock_log）：IN 入库 / OUT 领用 / ADJUST 盘盈盘亏调整。
 */
@Data
@TableName("sp_stock_log")
public class SpStockLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long partId;

    /** IN / OUT / ADJUST */
    private String changeType;

    /** 本次变动数量（正数，方向由 changeType 与 before/after 体现） */
    private Integer quantity;

    private Integer beforeQty;

    private Integer afterQty;

    /** 关联单据 ID（领用记录 ID 等） */
    private Long refId;

    private Long operatorId;

    private String remark;

    private LocalDateTime createdAt;
}
