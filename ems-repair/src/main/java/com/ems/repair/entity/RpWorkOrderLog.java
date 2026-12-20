package com.ems.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工单流转日志（rp_work_order_log），详情页时间线来源。
 */
@Data
@TableName("rp_work_order_log")
public class RpWorkOrderLog {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long workOrderId;

    /** CREATE/ASSIGN/REASSIGN/ACCEPT/COMPLETE/CONFIRM/REJECT/CANCEL/SHORTAGE/PRIORITY_CHANGE/SUPPLEMENT_MERGE */
    private String action;

    private String fromStatus;

    private String toStatus;

    private Long operatorId;

    private String remark;

    private LocalDateTime createdAt;
}
