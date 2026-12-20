package com.ems.schedule.dto;

import com.fasterxml.jackson.annotation.JsonFormat;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

import java.time.LocalDate;
import java.util.List;

/**
 * 批量排班入参（《03》7）：同一日期一次可排多名技术员。
 */
@Data
public class DutyCreateDTO {

    @NotNull(message = "请选择值班日期")
    @JsonFormat(pattern = "yyyy-MM-dd")
    private LocalDate dutyDate;

    @NotEmpty(message = "请至少选择一名技术员")
    private List<Long> technicianIds;

    private String remark;
}
