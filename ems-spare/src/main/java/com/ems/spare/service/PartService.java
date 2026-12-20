package com.ems.spare.service;

import com.ems.common.api.PageQuery;
import com.ems.common.api.PageResult;
import com.ems.spare.dto.PartCreateDTO;
import com.ems.spare.dto.PartQuery;
import com.ems.spare.dto.PartUpdateDTO;
import com.ems.spare.dto.StockAdjustDTO;
import com.ems.spare.vo.PartVO;
import com.ems.spare.vo.StockLogVO;

/**
 * 备件台账（《03》8、《开发文档》6.9）。库存只能通过入库 / 调整 / 领用三条路径变化。
 */
public interface PartService {

    PageResult<PartVO> page(PartQuery query);

    PartVO detail(Long id);

    PartVO create(PartCreateDTO dto);

    PartVO update(Long id, PartUpdateDTO dto);

    void delete(Long id);

    PartVO stockAdjust(Long id, StockAdjustDTO dto);

    PageResult<StockLogVO> logs(Long partId, PageQuery query);
}
