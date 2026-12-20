package com.ems.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 维修工单（rp_work_order）。version 由 MyBatis-Plus 乐观锁插件维护。
 */
@Data
@TableName("rp_work_order")
public class RpWorkOrder {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** GD-yyyyMMdd-xxxx / PM-yyyyMMdd-xxxx */
    private String orderNo;

    /** FAULT / PM */
    private String orderType;

    private Long requestId;

    private Long pmPlanId;

    private Long equipmentId;

    private Long deptId;

    private Long assigneeId;

    /** PENDING / ASSIGNED / IN_PROGRESS / WAITING_CONFIRM / CLOSED / CANCELLED */
    private String status;

    private String priority;

    private LocalDateTime assignedAt;

    private LocalDateTime acceptedAt;

    private LocalDateTime completedAt;

    private LocalDateTime confirmedAt;

    private LocalDateTime closedAt;

    private LocalDateTime cancelledAt;

    private String faultCause;

    private String repairAction;

    private BigDecimal workHours;

    private LocalDateTime recoveryTime;

    private Integer downtimeMinutes;

    private Integer rejectCount;

    private String rejectReason;

    private String cancelReason;

    private Integer equipmentRestored;

    private Integer shortageFlag;

    @Version
    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public boolean shortageOn() {
        return shortageFlag != null && shortageFlag == 1;
    }
}
