package com.ems.common.api;

/**
 * 枚举 / 下拉选项：{"value":"PENDING","label":"待派工"}。
 * 前端所有枚举文案均由此下发，禁止在模板里硬编码中文（《03》1.5）。
 */
public record OptionVO(String value, String label) {
}
