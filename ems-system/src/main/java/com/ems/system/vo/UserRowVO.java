package com.ems.system.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户列表 / 详情行。password_hash 永不出现在响应中（《03》3.1）。
 */
@Data
@Builder
public class UserRowVO {

    private Long id;
    private String username;
    private String realName;
    private String phone;
    private String role;
    private String roleLabel;
    private Long deptId;
    private String deptName;
    private Boolean isSupervisor;
    private Integer status;
    private LocalDateTime createdAt;
}
