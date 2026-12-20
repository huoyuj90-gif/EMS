package com.ems.common.enums;

import lombok.Getter;

/**
 * 库存变动类型：IN 入库 / OUT 领用 / ADJUST 盘点调整（《02》2）。
 */
@Getter
public enum StockChangeType implements CodedEnum {

    IN("入库"),
    OUT("领用"),
    ADJUST("库存调整");

    private final String label;

    StockChangeType(String label) {
        this.label = label;
    }

    @Override
    public String getCode() {
        return name();
    }
}
