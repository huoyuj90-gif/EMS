package com.ems.equipment.service;

/**
 * 设备状态重算（I2'）：MAINTENANCE ⟺ 存在活动停机工单 或 manual_maintenance=1。
 * 报修、确认关闭、取消、停用等所有入口统一收口到这里（《06》风险对策）。
 */
public interface EquipmentStatusService {

    void recalc(Long equipmentId);
}
