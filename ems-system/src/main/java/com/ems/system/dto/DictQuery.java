package com.ems.system.dto;

import com.ems.common.api.PageQuery;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 字典列表查询：typeCode 过滤 + 关键字（项编码/名称）。
 */
@Data
@EqualsAndHashCode(callSuper = true)
public class DictQuery extends PageQuery {

    private String typeCode;
    private String keyword;
}
