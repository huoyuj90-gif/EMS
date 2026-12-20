package com.ems.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 设备锁（rp_equipment_lock）。equipment_id 即主键，天然保证「一设备一活动工单」。
 */
@Data
@TableName("rp_equipment_lock")
public class RpEquipmentLock {

    @TableId(value = "equipment_id", type = IdType.INPUT)
    private Long equipmentId;

    private Long workOrderId;

    private LocalDateTime lockedAt;

    private Long lockedBy;
}
