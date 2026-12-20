package com.ems.equipment.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ems.common.api.ErrorCode;
import com.ems.common.exception.BizException;
import com.ems.equipment.dto.CategoryDTO;
import com.ems.equipment.entity.EqCategory;
import com.ems.equipment.entity.EqEquipment;
import com.ems.equipment.mapper.EqCategoryMapper;
import com.ems.equipment.mapper.EqEquipmentMapper;
import com.ems.equipment.service.CategoryService;
import com.ems.equipment.vo.CategoryNodeVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * 设备分类实现。code 为 2~8 位大写字母数字，参与设备编号生成，创建后不可改。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class CategoryServiceImpl implements CategoryService {

    private final EqCategoryMapper categoryMapper;
    private final EqEquipmentMapper equipmentMapper;

    @Override
    public List<CategoryNodeVO> tree() {
        List<EqCategory> all = categoryMapper.selectList(Wrappers.<EqCategory>lambdaQuery()
                .orderByAsc(EqCategory::getSortOrder)
                .orderByAsc(EqCategory::getId));
        Map<Long, Long> counts = equipmentCountByCategory();
        Map<Long, CategoryNodeVO> nodes = new LinkedHashMap<>();
        for (EqCategory category : all) {
            nodes.put(category.getId(), toNode(category, counts.getOrDefault(category.getId(), 0L)));
        }
        List<CategoryNodeVO> roots = new ArrayList<>();
        for (CategoryNodeVO node : nodes.values()) {
            CategoryNodeVO parent = node.getParentId() == null ? null : nodes.get(node.getParentId());
            if (parent == null) {
                roots.add(node);
            } else {
                parent.getChildren().add(node);
            }
        }
        return roots;
    }

    @Override
    @Transactional
    public CategoryNodeVO create(CategoryDTO dto) {
        String code = requireCode(dto.getCode());
        if (countByCode(code) > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "分类编码已存在：" + code);
        }
        long parentId = dto.getParentId() == null ? 0L : dto.getParentId();
        if (parentId != 0L && categoryMapper.selectById(parentId) == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "父级分类不存在");
        }
        EqCategory category = new EqCategory();
        category.setParentId(parentId);
        category.setName(dto.getName().trim());
        category.setCode(code);
        category.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        try {
            categoryMapper.insert(category);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "分类编码已存在：" + code);
        }
        log.info("[category] 新增分类 {} {} {}", category.getId(), code, category.getName());
        return toNode(category, 0L);
    }

    @Override
    @Transactional
    public CategoryNodeVO update(Long id, CategoryDTO dto) {
        EqCategory existing = requireCategory(id);
        if (dto.getParentId() != null && !dto.getParentId().equals(existing.getParentId())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不允许修改父级分类；如需调整请新建分类");
        }
        if (StringUtils.hasText(dto.getCode()) && !dto.getCode().trim().equalsIgnoreCase(existing.getCode())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "分类编码参与设备编号生成，创建后不可修改");
        }
        categoryMapper.update(null, Wrappers.<EqCategory>lambdaUpdate()
                .eq(EqCategory::getId, id)
                .set(EqCategory::getName, dto.getName().trim())
                .set(EqCategory::getSortOrder, dto.getSortOrder() == null ? existing.getSortOrder() : dto.getSortOrder()));
        log.info("[category] 修改分类 {} {}", id, dto.getName());
        return toNode(requireCategory(id), countEquipment(id));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        requireCategory(id);
        long children = categoryMapper.selectCount(Wrappers.<EqCategory>lambdaQuery().eq(EqCategory::getParentId, id));
        if (children > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该分类下还有 " + children + " 个子分类，请先删除子分类");
        }
        long equipmentCount = countEquipment(id);
        if (equipmentCount > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该分类下还有 " + equipmentCount + " 台设备，不能删除");
        }
        categoryMapper.deleteById(id);
        log.info("[category] 删除分类 {}", id);
    }

    private EqCategory requireCategory(Long id) {
        EqCategory category = categoryMapper.selectById(id);
        if (category == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "设备分类不存在");
        }
        return category;
    }

    private String requireCode(String code) {
        if (!StringUtils.hasText(code)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "分类编码不能为空");
        }
        String normalized = code.trim().toUpperCase();
        if (!normalized.matches("^[A-Z0-9]{2,8}$")) {
            throw new BizException(ErrorCode.BAD_REQUEST, "分类编码需为 2~8 位大写字母或数字");
        }
        return normalized;
    }

    private long countByCode(String code) {
        return categoryMapper.selectCount(Wrappers.<EqCategory>lambdaQuery().eq(EqCategory::getCode, code));
    }

    private long countEquipment(Long categoryId) {
        return equipmentMapper.selectCount(Wrappers.<EqEquipment>lambdaQuery().eq(EqEquipment::getCategoryId, categoryId));
    }

    private Map<Long, Long> equipmentCountByCategory() {
        return equipmentMapper.selectList(Wrappers.<EqEquipment>lambdaQuery().select(EqEquipment::getCategoryId))
                .stream()
                .filter(item -> item.getCategoryId() != null)
                .collect(Collectors.groupingBy(EqEquipment::getCategoryId, Collectors.counting()));
    }

    private CategoryNodeVO toNode(EqCategory category, long equipmentCount) {
        return CategoryNodeVO.builder()
                .id(category.getId())
                .parentId(category.getParentId())
                .name(category.getName())
                .code(category.getCode())
                .sortOrder(category.getSortOrder())
                .equipmentCount(equipmentCount)
                .build();
    }
}
