package com.ems.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 新增用户请求体（《03》3.1）。password 不传时默认 123456。
 */
@Data
public class UserCreateDTO {

    @NotBlank(message = "不能为空")
    @Pattern(regexp = "^[A-Za-z0-9_]{3,32}$", message = "需为 3~32 位字母、数字或下划线")
    private String username;

    @NotBlank(message = "不能为空")
    @Size(max = 32, message = "最多 32 个字符")
    private String realName;

    @Size(max = 20, message = "最多 20 个字符")
    private String phone;

    @NotBlank(message = "不能为空")
    private String role;

    private Long deptId;

    private Boolean isSupervisor;

    @Size(min = 6, max = 32, message = "长度需为 6~32 位")
    private String password;
}
