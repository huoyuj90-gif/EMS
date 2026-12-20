package com.ems.repair.service;

import com.ems.common.api.PageResult;
import com.ems.repair.dto.SupplementCreateDTO;
import com.ems.repair.dto.SupplementQuery;
import com.ems.repair.vo.SupplementVO;

import java.util.List;

/**
 * 补充报修（《开发文档》6.4 / 《03》5.2）。
 * 核心约束：不创建工单、不占用设备锁、不改变原工单状态与 assigned_at；同意权归主报修人，可代行但申请人不可自审。
 */
public interface SupplementService {

    SupplementVO create(SupplementCreateDTO dto);

    PageResult<SupplementVO> page(SupplementQuery query);

    /** 「待我处理」：作为主报修人待同意 + 满足代行条件的待同意单据。 */
    List<SupplementVO> pending();

    SupplementVO detail(Long id);

    SupplementVO approve(Long id);

    SupplementVO reject(Long id, String reason);

    SupplementVO withdraw(Long id);
}
