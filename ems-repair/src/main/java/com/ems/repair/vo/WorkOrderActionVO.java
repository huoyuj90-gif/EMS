package com.ems.repair.vo;

import lombok.Builder;
import lombok.Data;

/**
 * 流转接口统一精简响应（《03》6.2）。
 */
@Data
@Builder
public class WorkOrderActionVO {

    private Long id;
    private String orderNo;
    private String status;
    private String statusLabel;
    private String priority;
    private String priorityLabel;
    private Long assigneeId;
    private String assigneeName;
    private Boolean overdue;
    private Integer version;
}
