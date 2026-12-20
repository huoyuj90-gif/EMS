package com.ems.system.service;

import com.ems.common.api.PageResult;
import com.ems.system.dto.DictItemDTO;
import com.ems.system.dto.DictQuery;
import com.ems.system.vo.DictItemVO;

import java.util.List;

/**
 * 业务字典（《03》3.3）。状态机枚举不入库，见 {@link MetaService#enums()}。
 */
public interface DictService {

    PageResult<DictItemVO> page(DictQuery query);

    List<DictItemVO> listEnabled(String typeCode);

    DictItemVO create(DictItemDTO dto);

    DictItemVO update(Long id, DictItemDTO dto);

    void delete(Long id);
}
