package com.ems.repair.dto;

import com.ems.common.api.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 补充报修查询（《03》5.2）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class SupplementQuery extends PageQuery {

    private String status;

    private Long workOrderId;

    private Long applicantId;

    private String keyword;
}
