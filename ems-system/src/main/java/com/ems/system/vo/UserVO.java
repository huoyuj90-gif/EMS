package com.ems.system.vo;

import lombok.Builder;
import lombok.Data;

/**
 * 登录用户信息（/api/auth/login 与 /api/auth/me 共用）。不含 password_hash。
 */
@Data
@Builder
public class UserVO {

    private Long id;
    private String username;
    private String realName;
    private String role;
    private String roleLabel;
    private Long deptId;
    private String deptName;
    private Boolean isSupervisor;
}
