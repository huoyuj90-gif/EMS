package com.ems.common.enums;

import lombok.Getter;

/**
 * 补充报修状态。INVALID 表示原工单先进入终态导致自动失效。
 */
@Getter
public enum SupplementStatus implements CodedEnum {

    PENDING_APPROVAL("待审批"),
    MERGED("已并入"),
    REJECTED("已拒绝"),
    WITHDRAWN("已撤回"),
    INVALID("已失效");

    private final String label;

    SupplementStatus(String label) {
        this.label = label;
    }

    @Override
    public String getCode() {
        return name();
    }
}
