package com.ems.equipment.service;

import com.ems.equipment.dto.CategoryDTO;
import com.ems.equipment.vo.CategoryNodeVO;

import java.util.List;

/**
 * 设备分类（《03》4.1）。code 是设备编号的分类码，创建后不可改。
 */
public interface CategoryService {

    List<CategoryNodeVO> tree();

    CategoryNodeVO create(CategoryDTO dto);

    CategoryNodeVO update(Long id, CategoryDTO dto);

    void delete(Long id);
}
