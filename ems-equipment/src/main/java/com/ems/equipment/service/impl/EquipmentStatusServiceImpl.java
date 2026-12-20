package com.ems.equipment.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ems.common.enums.EquipmentStatus;
import com.ems.equipment.entity.EqEquipment;
import com.ems.equipment.mapper.EqEquipmentMapper;
import com.ems.equipment.service.EquipmentStatusService;
import com.ems.equipment.spi.ActiveOrderProvider;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 设备状态重算（I2'）：MAINTENANCE ⟺ 活动停机工单 或 manual_maintenance=1，否则 RUNNING。
 * 停用 / 报废为终态，重算不动它们。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EquipmentStatusServiceImpl implements EquipmentStatusService {

    private final EqEquipmentMapper equipmentMapper;
    private final ActiveOrderProvider activeOrderProvider;

    @Override
    @Transactional
    public void recalc(Long equipmentId) {
        EqEquipment equipment = equipmentMapper.selectById(equipmentId);
        if (equipment == null) {
            return;
        }
        String current = equipment.getStatus();
        if (EquipmentStatus.STOPPED.name().equals(current) || EquipmentStatus.SCRAPPED.name().equals(current)) {
            return;
        }
        boolean maintenance = activeOrderProvider.hasActiveDowntime(equipmentId) || equipment.manualMaintenanceOn();
        String target = maintenance ? EquipmentStatus.MAINTENANCE.name() : EquipmentStatus.RUNNING.name();
        if (!target.equals(current)) {
            equipmentMapper.update(null, Wrappers.<EqEquipment>lambdaUpdate()
                    .eq(EqEquipment::getId, equipmentId)
                    .set(EqEquipment::getStatus, target));
            log.info("[equipment] 状态重算 {}: {} -> {}", equipmentId, current, target);
        }
    }
}
