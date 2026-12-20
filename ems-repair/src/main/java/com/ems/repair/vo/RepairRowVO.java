package com.ems.repair.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 报修单列表行（《03》5.1 / 《05》3.6）。
 */
@Data
@Builder
public class RepairRowVO {

    private Long id;
    private String requestNo;
    private Long equipmentId;
    private String equipmentCode;
    private String equipmentName;
    private Long deptId;
    private String deptName;
    private Long reporterId;
    private String reporterName;
    private String faultDesc;
    private String priority;
    private String priorityLabel;
    private Boolean isDowntime;
    private String status;
    private String statusLabel;
    private LocalDateTime createdAt;

    /** 对应工单（一设备一活动工单，故最多一张未关闭工单） */
    private Long workOrderId;
    private String orderNo;
    private String orderStatus;
    private String orderStatusLabel;

    /** 是否允许当前用户撤销（仅工单 PENDING/ASSIGNED 且为本人或设备管理员） */
    private Boolean canCancel;

    private List<String> photos;
}
