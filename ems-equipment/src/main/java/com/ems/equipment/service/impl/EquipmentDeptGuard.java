package com.ems.equipment.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ems.common.api.ErrorCode;
import com.ems.common.exception.BizException;
import com.ems.common.spi.DeptReferenceGuard;
import com.ems.equipment.entity.EqEquipment;
import com.ems.equipment.mapper.EqEquipmentMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * 车间删除保护：车间下有设备（未删除）时拒绝（《03》3.2）。
 */
@Component
@RequiredArgsConstructor
public class EquipmentDeptGuard implements DeptReferenceGuard {

    private final EqEquipmentMapper equipmentMapper;

    @Override
    public void ensureDeletable(Long deptId) {
        long count = equipmentMapper.selectCount(Wrappers.<EqEquipment>lambdaQuery().eq(EqEquipment::getDeptId, deptId));
        if (count > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该车间下还有 " + count + " 台设备，不能删除");
        }
    }
}
