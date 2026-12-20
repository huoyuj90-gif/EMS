package com.ems.repair.service;

import com.ems.common.api.PageResult;
import com.ems.repair.dto.WorkOrderQuery;
import com.ems.repair.entity.RpWorkOrder;
import com.ems.repair.vo.WorkOrderActionVO;
import com.ems.repair.vo.WorkOrderDetailVO;
import com.ems.repair.vo.WorkOrderRowVO;

/**
 * 工单查询（《03》6.1）。数据范围：ADMIN/EQUIP_MANAGER 全厂、OPERATOR 本车间、TECHNICIAN 仅本人。
 */
public interface WorkOrderService {

    PageResult<WorkOrderRowVO> page(WorkOrderQuery query);

    PageResult<WorkOrderRowVO> my(WorkOrderQuery query);

    WorkOrderDetailVO detail(Long id);

    WorkOrderActionVO toActionVO(RpWorkOrder order);
}
