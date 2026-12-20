package com.ems.schedule.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 排班行（周视图单元格）。editable=false 表示过去日期只读。
 */
@Data
@Builder
public class DutyVO {

    private Long id;
    private LocalDate dutyDate;
    private Long technicianId;
    private String technicianName;
    private String remark;
    private Boolean editable;
    private LocalDateTime createdAt;
}
