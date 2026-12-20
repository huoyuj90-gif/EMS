package com.ems.repair.service;

import com.ems.repair.dto.AssignDTO;
import com.ems.repair.dto.CancelDTO;
import com.ems.repair.entity.RpWorkOrder;

/**
 * 工单状态机（《04》3）。所有流转统一走本接口，禁止在 Controller 里改状态。
 * M2 交付 ASSIGN / REASSIGN / ACCEPT / CANCEL；COMPLETE / CONFIRM / REJECT 属 M3（T36~T38）。
 */
public interface WorkOrderStateService {

    RpWorkOrder assign(Long orderId, AssignDTO dto);

    RpWorkOrder reassign(Long orderId, AssignDTO dto);

    RpWorkOrder accept(Long orderId);

    RpWorkOrder cancel(Long orderId, CancelDTO dto);
}
