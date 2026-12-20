package com.ems.system.service;

import com.ems.common.api.OptionVO;
import com.ems.system.vo.DictItemVO;
import com.ems.system.vo.MetaUserVO;

import java.util.List;
import java.util.Map;

/**
 * 元数据下发（《03》2）：枚举、业务字典、技术员与主管选择器。
 */
public interface MetaService {

    /** 全部枚举的中文标签，前端不硬编码。key 见《03》1.5。 */
    Map<String, List<OptionVO>> enums();

    List<DictItemVO> dicts(String typeCode);

    List<MetaUserVO> technicians();

    List<MetaUserVO> supervisors(Long deptId);
}
