package com.ems.common.security;

import lombok.Getter;

/**
 * 用户角色。单角色；生产主管为 OPERATOR + is_supervisor=1。
 * 取值与《02 数据库设计》枚举字典一致，禁止新增别名。
 */
@Getter
public enum Role {

    ADMIN("系统管理员"),
    EQUIP_MANAGER("设备管理员"),
    TECHNICIAN("维修技术员"),
    OPERATOR("生产人员");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public static Role fromCode(String code) {
        for (Role role : values()) {
            if (role.name().equals(code)) {
                return role;
            }
        }
        throw new IllegalArgumentException("未知角色：" + code);
    }
}
