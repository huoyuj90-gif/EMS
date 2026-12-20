package com.ems.repair.dto;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDateTime;

/**
 * 报完成（《03》6.2 / 《开发文档》6.7）。
 * 勾选停机的工单 recoveryTime 必填，且须 >= 停机开始时间、<= 当前时间。
 */
@Data
public class CompleteDTO {

    @NotBlank(message = "请填写故障原因")
    @Size(min = 5, max = 500, message = "故障原因不少于 5 个字符")
    private String faultCause;

    @NotBlank(message = "请填写处理措施")
    @Size(min = 5, max = 1000, message = "处理措施不少于 5 个字符")
    private String repairAction;

    @NotNull(message = "请填写实际工时")
    @DecimalMin(value = "0", inclusive = false, message = "实际工时必须大于 0")
    @DecimalMax(value = "720", message = "实际工时不能超过 720 小时")
    private BigDecimal workHours;

    /** 设备恢复时间，停机工单必填 */
    private LocalDateTime recoveryTime;
}
