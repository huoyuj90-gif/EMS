package com.ems.repair.service;

import com.ems.repair.entity.RpWorkOrder;

import java.time.LocalDateTime;

/**
 * 自动派工（《04》2）：负载优先，并列轮询；仅自动派工推进游标。
 */
public interface DispatchService {

    /**
     * 为刚创建的工单自动派工。
     *
     * @return 选中的技术员 ID；当日无值班技术员时返回 null（工单保持 PENDING 并通知设备管理员）
     */
    Long autoDispatch(RpWorkOrder order, LocalDateTime now);
}
