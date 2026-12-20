package com.ems.spare.dto;

import com.ems.common.api.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

/**
 * 领用记录查询：技术员只能看本人领用，设备管理员/管理员看全量。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class UsageQuery extends PageQuery {

    private Long workOrderId;

    private Long partId;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate startDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate endDate;
}
