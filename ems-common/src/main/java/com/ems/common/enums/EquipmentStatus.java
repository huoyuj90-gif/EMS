package com.ems.common.enums;

import lombok.Getter;

/**
 * 设备状态。停用 / 报废不可报修，仅由业务事件驱动变更。
 */
@Getter
public enum EquipmentStatus implements CodedEnum {

    RUNNING("运行中"),
    MAINTENANCE("维修中"),
    STOPPED("停用"),
    SCRAPPED("报废");

    private final String label;

    EquipmentStatus(String label) {
        this.label = label;
    }

    @Override
    public String getCode() {
        return name();
    }
}
