package com.ems.stat.dto;

import lombok.Data;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * 统计查询公共参数（《03》§10）：日期区间必填，车间/分类可选；故障分析另有聚合维度。
 * 若不传日期，服务层默认取「今天往前 30 天」。
 */
@Data
public class StatQuery {

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;

    private Long deptId;

    private Long categoryId;

    /** EQUIPMENT（默认）/ CATEGORY / DEPT，仅故障分析使用。 */
    private String dimension;
}
