package com.ems.spare.service;

import com.ems.common.api.PageResult;
import com.ems.spare.dto.UsageCreateDTO;
import com.ems.spare.dto.UsageQuery;
import com.ems.spare.vo.UsageVO;

import java.util.List;

/**
 * 备件领用（《03》8、《开发文档》6.9）：库存硬拦截 + 立即扣减 + 写流水。
 */
public interface SpareUsageService {

    UsageVO create(UsageCreateDTO dto);

    PageResult<UsageVO> page(UsageQuery query);

    /** 工单详情领用区：按工单取全部领用记录（调用方已做数据范围校验）。 */
    List<UsageVO> listByWorkOrder(Long workOrderId);
}
