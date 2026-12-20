package com.ems.system.service;

import com.ems.system.dto.DepartmentDTO;
import com.ems.system.vo.DepartmentVO;

import java.util.List;

/**
 * 车间管理（《03》3.2）。删除前校验用户与设备引用。
 */
public interface DepartmentService {

    List<DepartmentVO> list();

    DepartmentVO create(DepartmentDTO dto);

    DepartmentVO update(Long id, DepartmentDTO dto);

    void delete(Long id);
}
