package com.ems.equipment.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 设备台账（eq_equipment）。dept_id 是取自位置（产线的父级车间）的冗余字段，
 * 让权限过滤与报表「按车间筛选」不必 join eq_location（《02》3.6）。
 */
@Data
@TableName("eq_equipment")
public class EqEquipment {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** EQ-{分类码}-{4 位} */
    private String code;

    private String name;

    private Long categoryId;

    /** 产线级位置 */
    private Long locationId;

    private Long deptId;

    private String model;

    private String manufacturer;

    private LocalDate purchaseDate;

    /** RUNNING / MAINTENANCE / STOPPED / SCRAPPED */
    private String status;

    /** 1=人工保持维修中（无活动工单但设备未恢复），I2' 的载体 */
    private Integer manualMaintenance;

    private String qrCodeUrl;

    private String remark;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    /**
     * 语义便捷方法。故意不使用 is 前缀：Lombok 已生成 getManualMaintenance()，
     * 再出现 isManualMaintenance() 会被 MyBatis 判为「同名属性类型冲突的 getter」而抛
     * ReflectionException（曾导致设备插入失败）。
     */
    public boolean manualMaintenanceOn() {
        return manualMaintenance != null && manualMaintenance == 1;
    }
}
