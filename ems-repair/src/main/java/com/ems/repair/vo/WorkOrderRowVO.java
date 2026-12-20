package com.ems.repair.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 工单列表行（《03》6.1）。overdue 由后端按 URGENT+ASSIGNED+>2h 计算，前端可本地复算。
 */
@Data
@Builder
public class WorkOrderRowVO {

    private Long id;
    private String orderNo;
    private String orderType;
    private Long equipmentId;
    private String equipmentName;
    private String equipmentCode;
    private Long deptId;
    private String deptName;
    private String status;
    private String statusLabel;
    private String priority;
    private String priorityLabel;
    private Long assigneeId;
    private String assigneeName;
    private LocalDateTime assignedAt;
    private LocalDateTime createdAt;
    private Boolean downtime;
    private Boolean overdue;
    private Boolean shortage;
}
