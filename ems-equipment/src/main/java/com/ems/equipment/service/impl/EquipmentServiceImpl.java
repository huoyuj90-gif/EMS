package com.ems.equipment.service.impl;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ems.common.api.ErrorCode;
import com.ems.common.api.PageResult;
import com.ems.common.context.UserContext;
import com.ems.common.enums.EquipmentStatus;
import com.ems.common.exception.BizException;
import com.ems.common.security.LoginUser;
import com.ems.equipment.dto.EquipmentDTO;
import com.ems.equipment.dto.EquipmentQuery;
import com.ems.equipment.dto.EquipmentStatusDTO;
import com.ems.equipment.entity.EqCategory;
import com.ems.equipment.entity.EqEquipment;
import com.ems.equipment.entity.EqLocation;
import com.ems.equipment.mapper.EqCategoryMapper;
import com.ems.equipment.mapper.EqEquipmentMapper;
import com.ems.equipment.mapper.EqLocationMapper;
import com.ems.equipment.service.EquipmentService;
import com.ems.equipment.service.QrCodeService;
import com.ems.equipment.spi.ActiveOrderProvider;
import com.ems.equipment.vo.ActiveOrderBrief;
import com.ems.equipment.vo.EquipmentStatusVO;
import com.ems.equipment.vo.EquipmentVO;
import com.ems.equipment.vo.ScanVO;
import com.ems.system.entity.SysDepartment;
import com.ems.system.mapper.SysDepartmentMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 设备台账实现。关键约束（《02》3.6 / 《03》4.2）：
 * <ul>
 *   <li>code = EQ-{分类码}-{4 位}，按分类递增，唯一索引兜底冲突重试；</li>
 *   <li>dept_id 冗余自产线的父级车间；设备只能挂 level=3 的产线；</li>
 *   <li>状态只能经受限目标值变更，有活动工单时停用 / 报废 / 恢复一律拒绝；</li>
 *   <li>OPERATOR / TECHNICIAN 只能看本车间设备。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EquipmentServiceImpl implements EquipmentService {

    private static final String CODE_PREFIX = "EQ-";
    private static final int MAX_SEQUENCE = 9999;

    private final EqEquipmentMapper equipmentMapper;
    private final EqCategoryMapper categoryMapper;
    private final EqLocationMapper locationMapper;
    private final SysDepartmentMapper departmentMapper;
    private final ActiveOrderProvider activeOrderProvider;
    private final QrCodeService qrCodeService;

    @Override
    public PageResult<EquipmentVO> page(EquipmentQuery query) {
        long pageNum = query.normalizedPageNum();
        long pageSize = query.normalizedPageSize();
        LoginUser user = UserContext.require();
        Long deptFilter = user.hasGlobalDataScope() ? query.getDeptId() : user.deptId();
        if (!user.hasGlobalDataScope() && deptFilter == null) {
            return PageResult.empty(pageNum, pageSize);
        }

        LambdaQueryWrapper<EqEquipment> wrapper = Wrappers.<EqEquipment>lambdaQuery();
        String keyword = trimToNull(query.getKeyword());
        if (keyword != null) {
            wrapper.and(w -> w.like(EqEquipment::getCode, keyword).or().like(EqEquipment::getName, keyword));
        }
        if (deptFilter != null) {
            wrapper.eq(EqEquipment::getDeptId, deptFilter);
        }
        if (query.getCategoryId() != null) {
            wrapper.eq(EqEquipment::getCategoryId, query.getCategoryId());
        }
        if (query.getLocationId() != null) {
            Set<Long> locationIds = collectLocationIds(query.getLocationId());
            wrapper.in(EqEquipment::getLocationId, locationIds.isEmpty() ? List.of(-1L) : locationIds);
        }
        String status = trimToNull(query.getStatus());
        if (status != null) {
            wrapper.eq(EqEquipment::getStatus, status.toUpperCase());
        }
        wrapper.orderByAsc(EqEquipment::getCode);

        Page<EqEquipment> page = equipmentMapper.selectPage(new Page<>(pageNum, pageSize), wrapper);
        ReferenceData refs = loadReferenceData();
        List<EquipmentVO> rows = page.getRecords().stream().map(item -> toVO(item, refs)).toList();
        return PageResult.of(rows, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public EquipmentVO detail(Long id) {
        EqEquipment equipment = requireEquipment(id);
        checkScope(equipment.getDeptId());
        EquipmentVO vo = toVO(equipment, loadReferenceData());
        vo.setActiveOrder(activeOrderProvider.findActive(id));
        return vo;
    }

    @Override
    @Transactional
    public EquipmentVO create(EquipmentDTO dto) {
        EqCategory category = requireCategory(dto.getCategoryId());
        ResolvedLocation location = resolveLocation(dto.getLocationId());

        EqEquipment equipment = new EqEquipment();
        equipment.setName(dto.getName().trim());
        equipment.setCategoryId(category.getId());
        equipment.setLocationId(location.location().getId());
        equipment.setDeptId(location.deptId());
        equipment.setModel(trimToNull(dto.getModel()));
        equipment.setManufacturer(trimToNull(dto.getManufacturer()));
        equipment.setPurchaseDate(dto.getPurchaseDate());
        equipment.setRemark(trimToNull(dto.getRemark()));
        equipment.setStatus(EquipmentStatus.RUNNING.name());
        equipment.setManualMaintenance(0);
        equipment.setDeleted(0);

        String code = insertWithGeneratedCode(equipment, category.getCode());
        try {
            String qrUrl = qrCodeService.ensureQrCode(code);
            equipmentMapper.update(null, Wrappers.<EqEquipment>lambdaUpdate()
                    .eq(EqEquipment::getId, equipment.getId())
                    .set(EqEquipment::getQrCodeUrl, qrUrl));
        } catch (BizException ex) {
            // 二维码失败不影响台账建档，详情页可重新生成
            log.warn("[equipment] 二维码生成失败 code={}：{}", code, ex.getMessage());
        }
        log.info("[equipment] 新增设备 {} {}（dept={}）", equipment.getId(), code, equipment.getDeptId());
        return detail(equipment.getId());
    }

    @Override
    @Transactional
    public EquipmentVO update(Long id, EquipmentDTO dto) {
        EqEquipment existing = requireEquipment(id);
        checkScope(existing.getDeptId());
        if (!existing.getCategoryId().equals(dto.getCategoryId())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "设备编码包含分类码，不支持修改分类；如需变更请新增设备");
        }
        ResolvedLocation location = resolveLocation(dto.getLocationId());
        equipmentMapper.update(null, Wrappers.<EqEquipment>lambdaUpdate()
                .eq(EqEquipment::getId, id)
                .set(EqEquipment::getName, dto.getName().trim())
                .set(EqEquipment::getLocationId, location.location().getId())
                .set(EqEquipment::getDeptId, location.deptId())
                .set(EqEquipment::getModel, trimToNull(dto.getModel()))
                .set(EqEquipment::getManufacturer, trimToNull(dto.getManufacturer()))
                .set(EqEquipment::getPurchaseDate, dto.getPurchaseDate())
                .set(EqEquipment::getRemark, trimToNull(dto.getRemark())));
        log.info("[equipment] 修改设备 {} {}", id, dto.getName());
        return detail(id);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        requireEquipment(id);
        ActiveOrderBrief active = activeOrderProvider.findActive(id);
        if (active != null) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "该设备有未关闭工单 " + active.orderNo() + "，请先关闭或取消工单");
        }
        equipmentMapper.deleteById(id);
        log.info("[equipment] 逻辑删除设备 {}", id);
    }

    @Override
    @Transactional
    public EquipmentStatusVO changeStatus(Long id, EquipmentStatusDTO dto) {
        EqEquipment equipment = requireEquipment(id);
        EquipmentStatus current = parseStatus(equipment.getStatus());
        EquipmentStatus target = parseTargetStatus(dto.getTargetStatus());
        ActiveOrderBrief active = activeOrderProvider.findActive(id);
        boolean manual = equipment.manualMaintenanceOn();

        switch (target) {
            case STOPPED -> {
                if (current == EquipmentStatus.STOPPED) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "设备已是停用状态");
                }
                if (current == EquipmentStatus.SCRAPPED) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "报废设备不可再设为停用");
                }
                rejectWhenActive(active);
            }
            case SCRAPPED -> {
                if (current == EquipmentStatus.SCRAPPED) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "设备已报废");
                }
                rejectWhenActive(active);
            }
            case RUNNING -> {
                if (current == EquipmentStatus.SCRAPPED) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "报废设备不可恢复运行");
                }
                if (current == EquipmentStatus.RUNNING) {
                    throw new BizException(ErrorCode.BAD_REQUEST, "设备已是运行中");
                }
                boolean fromStopped = current == EquipmentStatus.STOPPED;
                boolean fromManualMaintenance = current == EquipmentStatus.MAINTENANCE && manual;
                if (!fromStopped && !fromManualMaintenance) {
                    throw new BizException(ErrorCode.BAD_REQUEST,
                            "仅停用设备或人工保持维修中的设备可恢复运行；当前状态为「" + current.getLabel() + "」");
                }
                rejectWhenActive(active);
            }
            default -> throw new BizException(ErrorCode.BAD_REQUEST, "不支持的目标状态：" + target.getCode());
        }

        equipmentMapper.update(null, Wrappers.<EqEquipment>lambdaUpdate()
                .eq(EqEquipment::getId, id)
                .set(EqEquipment::getStatus, target.name())
                .set(EqEquipment::getManualMaintenance, 0));
        log.info("[equipment] 状态变更 {} {} -> {}（备注：{}）", id, current.name(), target.name(), dto.getRemark());
        EqEquipment updated = requireEquipment(id);
        return EquipmentStatusVO.builder()
                .id(updated.getId())
                .code(updated.getCode())
                .status(updated.getStatus())
                .statusLabel(parseStatus(updated.getStatus()).getLabel())
                .manualMaintenance(updated.manualMaintenanceOn())
                .build();
    }

    @Override
    public byte[] qrCodePng(Long id) {
        EqEquipment equipment = requireEquipment(id);
        checkScope(equipment.getDeptId());
        return qrCodeService.pngBytes(equipment.getCode());
    }

    @Override
    public ScanVO scan(String code) {
        String normalized = trimToNull(code);
        if (normalized == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "缺少设备编码参数 code");
        }
        EqEquipment equipment = equipmentMapper.selectOne(Wrappers.<EqEquipment>lambdaQuery()
                .eq(EqEquipment::getCode, normalized.toUpperCase())
                .last("LIMIT 1"));
        if (equipment == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "设备不存在：" + normalized);
        }
        EquipmentVO vo = toVO(equipment, loadReferenceData());
        return ScanVO.builder()
                .equipment(vo)
                .activeOrder(activeOrderProvider.findActive(equipment.getId()))
                .build();
    }

    private void rejectWhenActive(ActiveOrderBrief active) {
        if (active != null) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "该设备有未关闭工单 " + active.orderNo() + "，请先关闭或取消工单");
        }
    }

    private EquipmentStatus parseStatus(String code) {
        try {
            return EquipmentStatus.valueOf(code);
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "设备状态数据异常：" + code);
        }
    }

    private EquipmentStatus parseTargetStatus(String code) {
        String normalized = code == null ? "" : code.trim().toUpperCase();
        for (EquipmentStatus status : EquipmentStatus.values()) {
            if (status.name().equals(normalized)) {
                if (status == EquipmentStatus.MAINTENANCE) {
                    throw new BizException(ErrorCode.BAD_REQUEST,
                            "维修中状态由报修 / 关单自动流转，不能手工设置");
                }
                return status;
            }
        }
        throw new BizException(ErrorCode.BAD_REQUEST, "目标状态仅支持 STOPPED / SCRAPPED / RUNNING：" + code);
    }

    private String insertWithGeneratedCode(EqEquipment equipment, String categoryCode) {
        String prefix = CODE_PREFIX + categoryCode + "-";
        for (int attempt = 0; attempt < 3; attempt++) {
            String maxCode = equipmentMapper.selectMaxCode(prefix);
            int sequence = 1;
            if (maxCode != null && maxCode.length() > prefix.length()) {
                try {
                    sequence = Integer.parseInt(maxCode.substring(prefix.length())) + 1;
                } catch (NumberFormatException ex) {
                    sequence = 1;
                }
            }
            if (sequence > MAX_SEQUENCE) {
                throw new BizException(ErrorCode.CONFLICT, "分类 " + categoryCode + " 的设备编号已用尽（9999）");
            }
            String code = prefix + String.format("%04d", sequence);
            equipment.setCode(code);
            try {
                equipmentMapper.insert(equipment);
                return code;
            } catch (DuplicateKeyException ex) {
                log.warn("[equipment] 编码冲突重试：{}", code);
            }
        }
        throw new BizException(ErrorCode.CONFLICT, "设备编号生成冲突，请重试");
    }

    private EqEquipment requireEquipment(Long id) {
        EqEquipment equipment = equipmentMapper.selectById(id);
        if (equipment == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "设备不存在");
        }
        return equipment;
    }

    private EqCategory requireCategory(Long categoryId) {
        EqCategory category = categoryMapper.selectById(categoryId);
        if (category == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "设备分类不存在");
        }
        return category;
    }

    private ResolvedLocation resolveLocation(Long locationId) {
        EqLocation location = locationMapper.selectById(locationId);
        if (location == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "位置不存在");
        }
        if (location.getLevel() == null || location.getLevel() != 3) {
            throw new BizException(ErrorCode.BAD_REQUEST, "设备只能挂在产线（第三级位置）下，请选择到产线");
        }
        EqLocation workshop = locationMapper.selectById(location.getParentId());
        if (workshop == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "产线缺少上级车间节点");
        }
        // 二级位置与 sys_department 以编码对应（如 D01），设备 dept_id 冗余该车间主键（《02》3.6）
        SysDepartment dept = departmentMapper.selectOne(Wrappers.<SysDepartment>lambdaQuery()
                .eq(SysDepartment::getCode, workshop.getCode())
                .last("LIMIT 1"));
        if (dept == null) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "产线所属车间「" + workshop.getName() + "」未在车间管理中登记，位置编码需与车间编码一致（如 D01）");
        }
        if (dept.getStatus() != null && dept.getStatus() == 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "产线所属车间已停用，请先在车间管理中启用");
        }
        return new ResolvedLocation(location, dept.getId());
    }

    private void checkScope(Long deptId) {
        LoginUser user = UserContext.require();
        if (user.hasGlobalDataScope()) {
            return;
        }
        if (user.deptId() == null || !user.deptId().equals(deptId)) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看其他车间的设备");
        }
    }

    private Set<Long> collectLocationIds(Long rootId) {
        List<EqLocation> all = locationMapper.selectList(null);
        Set<Long> result = new HashSet<>();
        Deque<Long> queue = new ArrayDeque<>();
        queue.add(rootId);
        while (!queue.isEmpty()) {
            Long current = queue.poll();
            if (!result.add(current)) {
                continue;
            }
            for (EqLocation item : all) {
                if (current.equals(item.getParentId())) {
                    queue.add(item.getId());
                }
            }
        }
        return result;
    }

    private ReferenceData loadReferenceData() {
        Map<Long, EqCategory> categories = categoryMapper.selectList(null).stream()
                .collect(Collectors.toMap(EqCategory::getId, item -> item, (a, b) -> a));
        Map<Long, EqLocation> locations = locationMapper.selectList(null).stream()
                .collect(Collectors.toMap(EqLocation::getId, item -> item, (a, b) -> a));
        Map<Long, String> deptNames = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(SysDepartment::getId, SysDepartment::getName, (a, b) -> a));
        return new ReferenceData(categories, locations, deptNames);
    }

    private EquipmentVO toVO(EqEquipment equipment, ReferenceData refs) {
        EquipmentStatus status = parseStatus(equipment.getStatus());
        EqCategory category = refs.categories().get(equipment.getCategoryId());
        return EquipmentVO.builder()
                .id(equipment.getId())
                .code(equipment.getCode())
                .name(equipment.getName())
                .categoryId(equipment.getCategoryId())
                .categoryName(category == null ? null : category.getName())
                .locationId(equipment.getLocationId())
                .locationPath(locationPath(equipment.getLocationId(), refs.locations()))
                .deptId(equipment.getDeptId())
                .deptName(refs.deptNames().get(equipment.getDeptId()))
                .model(equipment.getModel())
                .manufacturer(equipment.getManufacturer())
                .purchaseDate(equipment.getPurchaseDate())
                .status(status.name())
                .statusLabel(status.getLabel())
                .manualMaintenance(equipment.manualMaintenanceOn())
                .qrCodeUrl(equipment.getQrCodeUrl())
                .remark(equipment.getRemark())
                .createdAt(equipment.getCreatedAt())
                .build();
    }

    private String locationPath(Long locationId, Map<Long, EqLocation> locations) {
        List<String> names = new ArrayList<>();
        Long cursor = locationId;
        int guard = 0;
        while (cursor != null && cursor != 0L && guard++ < 5) {
            EqLocation location = locations.get(cursor);
            if (location == null) {
                break;
            }
            names.add(0, location.getName());
            cursor = location.getParentId();
        }
        return String.join("/", names);
    }

    private String trimToNull(String value) {
        return StringUtils.hasText(value) ? value.trim() : null;
    }

    private record ResolvedLocation(EqLocation location, Long deptId) {
    }

    private record ReferenceData(Map<Long, EqCategory> categories,
                                 Map<Long, EqLocation> locations,
                                 Map<Long, String> deptNames) {
    }
}
