package com.ems.schedule.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;

/**
 * 按周复制入参：把 fromWeekStart 起 7 天的排班复制到 toWeekStart 起 7 天（《03》7）。
 */
@Data
public class DutyCopyDTO {

    @NotNull(message = "请选择源周起始日")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate fromWeekStart;

    @NotNull(message = "请选择目标周起始日")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate toWeekStart;
}
