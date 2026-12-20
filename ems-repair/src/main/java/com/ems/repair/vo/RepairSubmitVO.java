package com.ems.repair.vo;

import lombok.Builder;
import lombok.Data;

/**
 * 提交报修响应（《03》5.1）：无值班人员时 status=PENDING、assigneeName=null。
 */
@Data
@Builder
public class RepairSubmitVO {

    private Long requestId;
    private String requestNo;
    private Long workOrderId;
    private String orderNo;
    private String status;
    private String statusLabel;
    private String assigneeName;
}
