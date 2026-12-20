package com.ems.equipment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 位置（eq_location）。三级自引用：1 厂区 → 2 车间 → 3 产线（《02》3.4）。
 */
@Data
@TableName("eq_location")
public class EqLocation {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 父级 ID，顶级为 0 */
    private Long parentId;

    /** 1 厂区 / 2 车间 / 3 产线 */
    private Integer level;

    private String name;

    private String code;

    private Integer sortOrder;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
