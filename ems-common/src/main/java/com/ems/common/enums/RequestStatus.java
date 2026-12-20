package com.ems.common.enums;

import lombok.Getter;

/**
 * 报修单状态。设备被占用时提交补充报修，主报修撤销后置 CANCELLED。
 */
@Getter
public enum RequestStatus implements CodedEnum {

    SUBMITTED("已提交"),
    CANCELLED("已撤销");

    private final String label;

    RequestStatus(String label) {
        this.label = label;
    }

    @Override
    public String getCode() {
        return name();
    }
}
