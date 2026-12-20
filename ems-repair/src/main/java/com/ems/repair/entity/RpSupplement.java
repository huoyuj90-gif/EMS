package com.ems.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 补充报修（rp_supplement）。M2 仅提供详情聚合的只读查询，提交/审批在 M3（T40）。
 */
@Data
@TableName("rp_supplement")
public class RpSupplement {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String supplementNo;

    private Long requestId;

    private Long workOrderId;

    private Long equipmentId;

    private Long deptId;

    private Long applicantId;

    private String supplementDesc;

    private String photos;

    /** PENDING_APPROVAL / MERGED / REJECTED / WITHDRAWN / INVALID */
    private String status;

    private Long approvedBy;

    private LocalDateTime approvedAt;

    private Integer isProxy;

    private String rejectReason;

    private LocalDateTime notifiedProxyAt;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;
}
