package com.ems.repair.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 调整优先级（《03》6.2）：状态不变，记录调整原因作为日志备注。
 */
@Data
public class PriorityDTO {

    @NotBlank(message = "请选择优先级")
    private String priority;

    @Size(max = 255, message = "调整原因不超过 255 字")
    private String reason;
}
