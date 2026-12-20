package com.ems.repair.service;

import com.ems.repair.dto.AssignDTO;
import com.ems.repair.dto.CancelDTO;
import com.ems.repair.dto.CompleteDTO;
import com.ems.repair.dto.PriorityDTO;
import com.ems.repair.dto.ShortageDTO;
import com.ems.repair.entity.RpWorkOrder;

/**
 * 工单状态机（《04》3、《03》6.2）。所有流转统一走本接口，禁止在 Controller 里改状态。
 * M2：ASSIGN / REASSIGN / ACCEPT / CANCEL；M3：COMPLETE / CONFIRM / REJECT / SHORTAGE / PRIORITY。
 */
public interface WorkOrderStateService {

    RpWorkOrder assign(Long orderId, AssignDTO dto);

    RpWorkOrder reassign(Long orderId, AssignDTO dto);

    RpWorkOrder accept(Long orderId);

    /** 报完成：必填校验 + 停机时长重算，状态 IN_PROGRESS → WAITING_CONFIRM。 */
    RpWorkOrder complete(Long orderId, CompleteDTO dto);

    /** 确认关闭：WAITING_CONFIRM → CLOSED，释放设备锁并重算设备状态。 */
    RpWorkOrder confirm(Long orderId, String remark);

    /** 驳回：WAITING_CONFIRM → IN_PROGRESS，reject_count + 1。 */
    RpWorkOrder reject(Long orderId, String reason);

    /** 缺件标记：状态不变，只置 shortage_flag 并通知设备管理员。 */
    RpWorkOrder shortage(Long orderId, ShortageDTO dto);

    /** 调整优先级：状态不变，记录原因。 */
    RpWorkOrder updatePriority(Long orderId, PriorityDTO dto);

    RpWorkOrder cancel(Long orderId, CancelDTO dto);
}
