package com.ems.equipment.spi;

import com.ems.equipment.vo.ActiveOrderBrief;

/**
 * 设备「当前活动工单」查询端口。
 * <p>
 * 设备模块不依赖 ems-repair（依赖方向是 repair → equipment），因此以端口反转：
 * 实现放在能同时看到工单表的模块（当前为 ems-application 的 JDBC 实现，M2 可由 ems-repair 接管）。
 */
public interface ActiveOrderProvider {

    /** 该设备的活动工单（PENDING/ASSIGNED/IN_PROGRESS/WAITING_CONFIRM），无则 null。 */
    ActiveOrderBrief findActive(Long equipmentId);

    boolean hasActive(Long equipmentId);

    /** 是否为「活动且勾选了设备停机」的工单，用于 I2' 状态重算。 */
    boolean hasActiveDowntime(Long equipmentId);
}
