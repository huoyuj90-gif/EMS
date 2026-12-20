package com.ems.equipment.service;

import com.ems.common.api.PageResult;
import com.ems.equipment.dto.EquipmentDTO;
import com.ems.equipment.dto.EquipmentQuery;
import com.ems.equipment.dto.EquipmentStatusDTO;
import com.ems.equipment.vo.EquipmentStatusVO;
import com.ems.equipment.vo.EquipmentVO;
import com.ems.equipment.vo.ScanVO;

/**
 * 设备台账（《03》4.2）。状态只能由受限目标值变更，且受活动工单约束。
 */
public interface EquipmentService {

    PageResult<EquipmentVO> page(EquipmentQuery query);

    EquipmentVO detail(Long id);

    EquipmentVO create(EquipmentDTO dto);

    EquipmentVO update(Long id, EquipmentDTO dto);

    void delete(Long id);

    EquipmentStatusVO changeStatus(Long id, EquipmentStatusDTO dto);

    byte[] qrCodePng(Long id);

    ScanVO scan(String code);
}
