package com.ems.spare.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 备件台账（sp_part）。
 */
@Data
@TableName("sp_part")
public class SpPart {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** PJ-0001 */
    private String partNo;

    private String name;

    private String spec;

    private String unit;

    private BigDecimal price;

    /** 当前库存，只允许通过入库/调整/领用三条路径变更 */
    private Integer stockQty;

    private Integer safetyStock;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public boolean lowStock() {
        int stock = stockQty == null ? 0 : stockQty;
        int safety = safetyStock == null ? 0 : safetyStock;
        return stock <= safety;
    }
}
