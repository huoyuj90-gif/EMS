package com.ems.repair.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 工单详情聚合（《03》6.1）：工单 + 报修单 + 补充报修 + 领用 + 时间线。
 */
@Data
@Builder
public class WorkOrderDetailVO {

    private Long id;
    private String orderNo;
    private String orderType;
    private String status;
    private String statusLabel;
    private String priority;
    private String priorityLabel;
    private Long assigneeId;
    private String assigneeName;
    private Long deptId;
    private String deptName;
    private Integer version;
    private Boolean overdue;
    private Boolean shortage;

    private LocalDateTime assignedAt;
    private LocalDateTime acceptedAt;
    private LocalDateTime completedAt;
    private LocalDateTime confirmedAt;
    private LocalDateTime closedAt;
    private LocalDateTime cancelledAt;
    private LocalDateTime createdAt;

    private String faultCause;
    private String repairAction;
    private java.math.BigDecimal workHours;
    private LocalDateTime recoveryTime;
    private Integer downtimeMinutes;
    private Integer rejectCount;
    private String rejectReason;
    private String cancelReason;
    private Boolean equipmentRestored;

    private EquipmentBrief equipment;
    private RequestBrief request;
    private List<SupplementRow> supplements;
    private List<UsageRow> usages;
    private List<LogRow> logs;

    /** 当前登录用户可执行的动作（仅用于按钮显隐，服务端仍强校验） */
    private List<String> allowedActions;

    @Data
    @Builder
    public static class EquipmentBrief {
        private Long id;
        private String code;
        private String name;
        private String deptName;
        private String status;
        private String statusLabel;
        private String locationPath;
    }

    @Data
    @Builder
    public static class RequestBrief {
        private Long id;
        private String requestNo;
        private Long reporterId;
        private String reporterName;
        private String faultDesc;
        private String priority;
        private Boolean isDowntime;
        private LocalDateTime downtimeStart;
        private List<String> photos;
        private LocalDateTime createdAt;
    }

    @Data
    @Builder
    public static class SupplementRow {
        private Long id;
        private String supplementNo;
        private Long applicantId;
        private String applicantName;
        private String supplementDesc;
        private String status;
        private String statusLabel;
        private Boolean isProxy;
        private String approvedByName;
        private String rejectReason;
        private LocalDateTime createdAt;
        private List<String> photos;
    }

    @Data
    @Builder
    public static class UsageRow {
        private Long id;
        private Long partId;
        private String partNo;
        private String partName;
        private String spec;
        private String unit;
        private Integer quantity;
        private java.math.BigDecimal unitPrice;
        private java.math.BigDecimal amount;
        private String usedByName;
        private LocalDateTime usedAt;
    }

    @Data
    @Builder
    public static class LogRow {
        private Long id;
        private String action;
        private String actionLabel;
        private String fromStatus;
        private String toStatus;
        private Long operatorId;
        private String operatorName;
        private String remark;
        private LocalDateTime createdAt;
    }
}
