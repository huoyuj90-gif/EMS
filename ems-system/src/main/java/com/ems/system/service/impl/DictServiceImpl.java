package com.ems.system.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ems.common.api.ErrorCode;
import com.ems.common.api.PageResult;
import com.ems.common.exception.BizException;
import com.ems.system.dto.DictItemDTO;
import com.ems.system.dto.DictQuery;
import com.ems.system.entity.SysDictItem;
import com.ems.system.mapper.SysDictItemMapper;
import com.ems.system.service.DictService;
import com.ems.system.vo.DictItemVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.List;

/**
 * 业务字典实现。typeCode + itemCode 唯一；typeCode / itemCode 创建后不可改。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DictServiceImpl implements DictService {

    private final SysDictItemMapper dictItemMapper;

    @Override
    public PageResult<DictItemVO> page(DictQuery query) {
        LambdaQueryWrapper<SysDictItem> wrapper = Wrappers.<SysDictItem>lambdaQuery();
        if (StringUtils.hasText(query.getTypeCode())) {
            wrapper.eq(SysDictItem::getTypeCode, query.getTypeCode().trim());
        }
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SysDictItem::getItemCode, keyword)
                    .or().like(SysDictItem::getItemLabel, keyword));
        }
        wrapper.orderByAsc(SysDictItem::getTypeCode)
                .orderByAsc(SysDictItem::getSortOrder)
                .orderByAsc(SysDictItem::getId);

        Page<SysDictItem> page = dictItemMapper.selectPage(
                new Page<>(query.normalizedPageNum(), query.normalizedPageSize()), wrapper);
        return PageResult.of(page.getRecords().stream().map(this::toVO).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public List<DictItemVO> listEnabled(String typeCode) {
        LambdaQueryWrapper<SysDictItem> wrapper = Wrappers.<SysDictItem>lambdaQuery()
                .eq(SysDictItem::getStatus, 1);
        if (StringUtils.hasText(typeCode)) {
            wrapper.eq(SysDictItem::getTypeCode, typeCode.trim());
        }
        wrapper.orderByAsc(SysDictItem::getTypeCode)
                .orderByAsc(SysDictItem::getSortOrder)
                .orderByAsc(SysDictItem::getId);
        return dictItemMapper.selectList(wrapper).stream().map(this::toVO).toList();
    }

    @Override
    @Transactional
    public DictItemVO create(DictItemDTO dto) {
        String typeCode = dto.getTypeCode().trim();
        String itemCode = dto.getItemCode().trim();
        long exists = dictItemMapper.selectCount(Wrappers.<SysDictItem>lambdaQuery()
                .eq(SysDictItem::getTypeCode, typeCode)
                .eq(SysDictItem::getItemCode, itemCode));
        if (exists > 0) {
            throw new BizException(ErrorCode.CONFLICT, "字典类型 " + typeCode + " 下已存在项编码 " + itemCode);
        }
        SysDictItem item = new SysDictItem();
        item.setTypeCode(typeCode);
        item.setTypeName(dto.getTypeName().trim());
        item.setItemCode(itemCode);
        item.setItemLabel(dto.getItemLabel().trim());
        item.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        item.setStatus(dto.getStatus() == null ? 1 : dto.getStatus());
        item.setRemark(StringUtils.hasText(dto.getRemark()) ? dto.getRemark().trim() : null);
        try {
            dictItemMapper.insert(item);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.CONFLICT, "字典项编码已存在：" + typeCode + " / " + itemCode);
        }
        log.info("[dict] 新增字典项 {} {} {}", item.getId(), typeCode, itemCode);
        return toVO(item);
    }

    @Override
    @Transactional
    public DictItemVO update(Long id, DictItemDTO dto) {
        requireItem(id);
        dictItemMapper.update(null, Wrappers.<SysDictItem>lambdaUpdate()
                .eq(SysDictItem::getId, id)
                .set(SysDictItem::getTypeName, dto.getTypeName().trim())
                .set(SysDictItem::getItemLabel, dto.getItemLabel().trim())
                .set(SysDictItem::getSortOrder, dto.getSortOrder() == null ? 0 : dto.getSortOrder())
                .set(SysDictItem::getStatus, dto.getStatus() == null ? 1 : dto.getStatus())
                .set(SysDictItem::getRemark, StringUtils.hasText(dto.getRemark()) ? dto.getRemark().trim() : null));
        log.info("[dict] 修改字典项 {}", id);
        return toVO(requireItem(id));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        requireItem(id);
        dictItemMapper.deleteById(id);
        log.info("[dict] 删除字典项 {}", id);
    }

    private SysDictItem requireItem(Long id) {
        SysDictItem item = dictItemMapper.selectById(id);
        if (item == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "字典项不存在");
        }
        return item;
    }

    private DictItemVO toVO(SysDictItem item) {
        return DictItemVO.builder()
                .id(item.getId())
                .typeCode(item.getTypeCode())
                .typeName(item.getTypeName())
                .itemCode(item.getItemCode())
                .itemLabel(item.getItemLabel())
                .sortOrder(item.getSortOrder())
                .status(item.getStatus())
                .remark(item.getRemark())
                .build();
    }
}
