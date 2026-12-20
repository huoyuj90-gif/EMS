package com.ems.common.enums;

/**
 * 可下发前端的枚举契约：code 入库存字符串，label 供前端展示，避免前端硬编码中文。
 */
public interface CodedEnum {

    String getCode();

    String getLabel();
}
