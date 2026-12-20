package com.ems.spare.dto;

import com.ems.common.api.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 备件台账查询：keyword 命中名称/编号/规格，lowStock=true 只看低于安全库存的备件。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class PartQuery extends PageQuery {

    private String keyword;

    private Boolean lowStock;
}
