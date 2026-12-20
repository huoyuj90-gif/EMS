package com.ems.system.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableLogic;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 用户（sys_user）。password_hash 永不出现在任何响应中。
 */
@Data
@TableName("sys_user")
public class SysUser {

    @TableId(type = IdType.AUTO)
    private Long id;

    private String username;

    private String passwordHash;

    private String realName;

    private String phone;

    /** ADMIN / EQUIP_MANAGER / TECHNICIAN / OPERATOR */
    private String role;

    private Long deptId;

    /** 1=生产主管（仅 OPERATOR 有效） */
    private Integer isSupervisor;

    /** 1启用 0停用 */
    private Integer status;

    @TableLogic
    private Integer deleted;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    public boolean isEnabled() {
        return status == null || status == 1;
    }

    public boolean isSupervisorFlag() {
        return isSupervisor != null && isSupervisor == 1;
    }
}
