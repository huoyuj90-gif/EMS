package com.ems.common.enums;

import lombok.Getter;

/**
 * 位置层级：1 厂区 / 2 车间 / 3 产线。设备只能挂 level=3 的产线节点（《02》3.4）。
 */
@Getter
public enum LocationLevel implements CodedEnum {

    PLANT("1", "厂区"),
    WORKSHOP("2", "车间"),
    LINE("3", "产线");

    private final String code;
    private final String label;

    LocationLevel(String code, String label) {
        this.code = code;
        this.label = label;
    }

    public static LocationLevel of(int level) {
        for (LocationLevel value : values()) {
            if (value.getCode().equals(String.valueOf(level))) {
                return value;
            }
        }
        throw new IllegalArgumentException("位置层级非法：" + level);
    }
}
