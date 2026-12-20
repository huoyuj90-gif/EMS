package com.ems.common.enums;

import lombok.Getter;

/**
 * 工单优先级。URGENT 且待接单超过 2 小时标记超时（前端标红置顶）。
 */
@Getter
public enum Priority implements CodedEnum {

    URGENT("紧急"),
    NORMAL("普通"),
    LOW("低");

    private final String label;

    Priority(String label) {
        this.label = label;
    }

    @Override
    public String getCode() {
        return name();
    }
}
