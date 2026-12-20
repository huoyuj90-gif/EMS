package com.ems.repair.service;

import com.ems.common.api.PageResult;
import com.ems.repair.dto.CancelDTO;
import com.ems.repair.dto.RepairQuery;
import com.ems.repair.dto.RepairSubmitDTO;
import com.ems.repair.vo.RepairRowVO;
import com.ems.repair.vo.RepairSubmitVO;

/**
 * 报修单（《03》5.1）。提交时同事务完成建单、建工单、加设备锁、状态重算与自动派工。
 */
public interface RepairService {

    RepairSubmitVO submit(RepairSubmitDTO dto);

    PageResult<RepairRowVO> page(RepairQuery query);

    /** 本人提交的报修单（H5）。 */
    PageResult<RepairRowVO> my(RepairQuery query);

    RepairRowVO detail(Long id);

    /** 撤销：仅对应工单仍为待派工 / 已派工时可用。 */
    void cancel(Long id, CancelDTO dto);
}
