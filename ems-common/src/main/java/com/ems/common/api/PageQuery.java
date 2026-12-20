package com.ems.common.api;

import lombok.Data;

/**
 * 分页入参基类：pageNum 默认 1，pageSize 默认 10、上限 100（《03》1.3）。
 * 查询 DTO 继承本类即可被 Spring 绑定为 query 参数。
 */
@Data
public class PageQuery {

    private static final long MAX_PAGE_SIZE = 100L;

    private long pageNum = 1L;
    private long pageSize = 10L;

    public long normalizedPageNum() {
        return pageNum < 1 ? 1 : pageNum;
    }

    public long normalizedPageSize() {
        if (pageSize < 1) {
            return 10L;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }
}
