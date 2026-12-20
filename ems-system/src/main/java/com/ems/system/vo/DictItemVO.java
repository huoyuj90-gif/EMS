package com.ems.system.vo;

import lombok.Builder;
import lombok.Data;

/**
 * 字典项（系统管理列表与 /api/meta/dicts 共用）。
 */
@Data
@Builder
public class DictItemVO {

    private Long id;
    private String typeCode;
    private String typeName;
    private String itemCode;
    private String itemLabel;
    private Integer sortOrder;
    private Integer status;
    private String remark;
}
