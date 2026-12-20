package com.ems.equipment.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ems.common.api.ErrorCode;
import com.ems.common.enums.LocationLevel;
import com.ems.common.exception.BizException;
import com.ems.equipment.dto.LocationDTO;
import com.ems.equipment.entity.EqEquipment;
import com.ems.equipment.entity.EqLocation;
import com.ems.equipment.mapper.EqEquipmentMapper;
import com.ems.equipment.mapper.EqLocationMapper;
import com.ems.equipment.service.LocationService;
import com.ems.equipment.vo.LocationNodeVO;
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
 * 位置树实现。约束（《02》3.4）：level 由父级推导，最多三级；删除前校验子节点与设备。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class LocationServiceImpl implements LocationService {

    private final EqLocationMapper locationMapper;
    private final EqEquipmentMapper equipmentMapper;

    @Override
    public List<LocationNodeVO> tree() {
        List<EqLocation> all = locationMapper.selectList(Wrappers.<EqLocation>lambdaQuery()
                .orderByAsc(EqLocation::getLevel)
                .orderByAsc(EqLocation::getSortOrder)
                .orderByAsc(EqLocation::getId));
        Map<Long, Long> counts = equipmentCountByLocation();
        Map<Long, LocationNodeVO> nodes = new LinkedHashMap<>();
        for (EqLocation location : all) {
            nodes.put(location.getId(), toNode(location, counts.getOrDefault(location.getId(), 0L)));
        }
        List<LocationNodeVO> roots = new ArrayList<>();
        for (LocationNodeVO node : nodes.values()) {
            LocationNodeVO parent = node.getParentId() == null ? null : nodes.get(node.getParentId());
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
    public LocationNodeVO create(LocationDTO dto) {
        long parentId = dto.getParentId() == null ? 0L : dto.getParentId();
        int level = 1;
        if (parentId != 0L) {
            EqLocation parent = locationMapper.selectById(parentId);
            if (parent == null) {
                throw new BizException(ErrorCode.BAD_REQUEST, "父级位置不存在");
            }
            if (parent.getLevel() >= 3) {
                throw new BizException(ErrorCode.BAD_REQUEST, "位置最多三级（厂区→车间→产线），产线不能再添加子节点");
            }
            level = parent.getLevel() + 1;
        }
        String code = requireCode(dto.getCode());
        if (countByCode(code) > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "位置编码已存在：" + code);
        }
        EqLocation location = new EqLocation();
        location.setParentId(parentId);
        location.setLevel(level);
        location.setName(dto.getName().trim());
        location.setCode(code);
        location.setSortOrder(dto.getSortOrder() == null ? 0 : dto.getSortOrder());
        try {
            locationMapper.insert(location);
        } catch (DuplicateKeyException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "位置编码已存在：" + code);
        }
        log.info("[location] 新增位置 {} level={} {}", location.getId(), level, location.getName());
        return toNode(location, 0L);
    }

    @Override
    @Transactional
    public LocationNodeVO update(Long id, LocationDTO dto) {
        EqLocation existing = requireLocation(id);
        if (dto.getParentId() != null && !dto.getParentId().equals(existing.getParentId())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "不允许修改父级位置；如需调整层级请删除后重建");
        }
        locationMapper.update(null, Wrappers.<EqLocation>lambdaUpdate()
                .eq(EqLocation::getId, id)
                .set(EqLocation::getName, dto.getName().trim())
                .set(EqLocation::getSortOrder, dto.getSortOrder() == null ? existing.getSortOrder() : dto.getSortOrder()));
        log.info("[location] 修改位置 {} {}", id, dto.getName());
        EqLocation updated = requireLocation(id);
        return toNode(updated, countEquipment(id));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        requireLocation(id);
        long children = locationMapper.selectCount(Wrappers.<EqLocation>lambdaQuery().eq(EqLocation::getParentId, id));
        if (children > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该位置下还有 " + children + " 个子节点，请先删除子节点");
        }
        long equipmentCount = countEquipment(id);
        if (equipmentCount > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该位置下还有 " + equipmentCount + " 台设备，请先调整设备位置");
        }
        locationMapper.deleteById(id);
        log.info("[location] 删除位置 {}", id);
    }

    private EqLocation requireLocation(Long id) {
        EqLocation location = locationMapper.selectById(id);
        if (location == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "位置不存在");
        }
        return location;
    }

    private String requireCode(String code) {
        if (!StringUtils.hasText(code)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "位置编码不能为空");
        }
        return code.trim().toUpperCase();
    }

    private long countByCode(String code) {
        return locationMapper.selectCount(Wrappers.<EqLocation>lambdaQuery().eq(EqLocation::getCode, code));
    }

    private long countEquipment(Long locationId) {
        return equipmentMapper.selectCount(Wrappers.<EqEquipment>lambdaQuery().eq(EqEquipment::getLocationId, locationId));
    }

    private Map<Long, Long> equipmentCountByLocation() {
        return equipmentMapper.selectList(Wrappers.<EqEquipment>lambdaQuery().select(EqEquipment::getLocationId))
                .stream()
                .filter(item -> item.getLocationId() != null)
                .collect(Collectors.groupingBy(EqEquipment::getLocationId, Collectors.counting()));
    }

    private LocationNodeVO toNode(EqLocation location, long equipmentCount) {
        return LocationNodeVO.builder()
                .id(location.getId())
                .parentId(location.getParentId())
                .level(location.getLevel())
                .levelLabel(LocationLevel.of(location.getLevel()).getLabel())
                .name(location.getName())
                .code(location.getCode())
                .sortOrder(location.getSortOrder())
                .equipmentCount(equipmentCount)
                .build();
    }
}
