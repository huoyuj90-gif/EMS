package com.ems.repair.dto;

import com.ems.common.api.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * 报修单列表查询（《03》5.1）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class RepairQuery extends PageQuery {

    private String status;

    private Long deptId;

    private Long equipmentId;

    /** 报修单号或设备名/编码模糊 */
    private String keyword;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate endDate;
}
