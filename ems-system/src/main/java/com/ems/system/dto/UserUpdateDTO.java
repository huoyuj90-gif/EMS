package com.ems.system.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 修改用户请求体（《03》3.1）：不含用户名与密码。
 */
@Data
public class UserUpdateDTO {

    @NotBlank(message = "不能为空")
    @Size(max = 32, message = "最多 32 个字符")
    private String realName;

    @Size(max = 20, message = "最多 20 个字符")
    private String phone;

    @NotBlank(message = "不能为空")
    private String role;

    private Long deptId;

    private Boolean isSupervisor;
}
