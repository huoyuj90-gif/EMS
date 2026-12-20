package com.ems.common.security;

/**
 * 登录态用户。由 JwtAuthInterceptor 解析 token 后放入 {@link com.ems.common.context.UserContext}。
 */
public record LoginUser(
        Long userId,
        String username,
        Role role,
        Long deptId,
        boolean supervisor
) {

    public boolean isAdmin() {
        return role == Role.ADMIN;
    }

    public boolean isEquipManager() {
        return role == Role.EQUIP_MANAGER;
    }

    public boolean isTechnician() {
        return role == Role.TECHNICIAN;
    }

    public boolean isOperator() {
        return role == Role.OPERATOR;
    }

    /** ADMIN / EQUIP_MANAGER 不受车间数据范围限制。 */
    public boolean hasGlobalDataScope() {
        return isAdmin() || isEquipManager();
    }
}
