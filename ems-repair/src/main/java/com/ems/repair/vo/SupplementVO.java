package com.ems.repair.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 补充报修行（《03》5.2 / 6.1 详情 supplements）。
 */
@Data
@Builder
public class SupplementVO {

    private Long id;
    private String supplementNo;
    private Long workOrderId;
    private String orderNo;
    private String orderStatus;
    private String orderStatusLabel;
    private Long equipmentId;
    private String equipmentCode;
    private String equipmentName;
    private Long deptId;
    private String deptName;
    private Long applicantId;
    private String applicantName;
    /** 主报修人 */
    private Long reporterId;
    private String reporterName;
    private String supplementDesc;
    private List<String> photos;
    private String status;
    private String statusLabel;
    private Long approvedBy;
    private String approvedByName;
    private LocalDateTime approvedAt;
    private Boolean isProxy;
    private String rejectReason;
    private LocalDateTime createdAt;
    /** 「待我处理」原因，如「主报修人已停用，可代行同意」 */
    private String pendingReason;
    private boolean canApprove;
    private boolean canReject;
    private boolean canWithdraw;
}
