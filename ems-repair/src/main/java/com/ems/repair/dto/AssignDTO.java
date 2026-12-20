package com.ems.repair.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

/**
 * 派工 / 转派入参（《03》6.2）。
 */
@Data
public class AssignDTO {

    @NotNull(message = "请选择技术员")
    private Long assigneeId;

    private String remark;
}
