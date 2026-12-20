package com.ems.common.enums;

import lombok.Getter;

/**
 * 工单类型。PM 属 V1.1，V1.0 只产生 FAULT。
 */
@Getter
public enum OrderType implements CodedEnum {

    FAULT("故障维修"),
    PM("预防性维护");

    private final String label;

    OrderType(String label) {
        this.label = label;
    }

    @Override
    public String getCode() {
        return name();
    }
}
