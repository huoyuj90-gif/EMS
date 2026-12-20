package com.ems.repair.dto;

import com.ems.common.api.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.List;

/**
 * 工单列表查询（《03》6.1）：status 支持多值，overdueOnly 只留超时单。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class WorkOrderQuery extends PageQuery {

    private String orderNo;

    /** 设备名称 / 编码模糊 */
    private String equipmentKeyword;

    private List<String> status;

    private String priority;

    private Long assigneeId;

    private Long deptId;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate startDate;

    @DateTimeFormat(pattern = "yyyy-MM-dd")
    private LocalDate endDate;

    private Boolean overdueOnly;

    /** createdAt_desc（默认，超时优先）/ createdAt_asc / priority */
    private String sort;
}
