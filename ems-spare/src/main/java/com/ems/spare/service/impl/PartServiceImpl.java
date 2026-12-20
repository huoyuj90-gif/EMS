package com.ems.spare.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ems.common.api.ErrorCode;
import com.ems.common.api.PageQuery;
import com.ems.common.api.PageResult;
import com.ems.common.context.UserContext;
import com.ems.common.exception.BizException;
import com.ems.spare.dto.PartCreateDTO;
import com.ems.spare.dto.PartQuery;
import com.ems.spare.dto.PartUpdateDTO;
import com.ems.spare.dto.StockAdjustDTO;
import com.ems.spare.entity.SpPart;
import com.ems.spare.entity.SpStockLog;
import com.ems.spare.entity.SpUsage;
import com.ems.spare.mapper.SpPartMapper;
import com.ems.spare.mapper.SpStockLogMapper;
import com.ems.spare.mapper.SpUsageMapper;
import com.ems.spare.service.PartService;
import com.ems.spare.vo.PartVO;
import com.ems.spare.vo.StockLogVO;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 备件台账实现。库存变更一律走带条件的原子 UPDATE（SpPartMapper），本类不改 stockQty 后 updateById。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PartServiceImpl implements PartService {

    private static final String TYPE_IN = "IN";
    private static final String TYPE_ADJUST = "ADJUST";
    private static final String TYPE_OUT = "OUT";
    private static final int MAX_NO_ATTEMPTS = 3;

    private final SpPartMapper partMapper;
    private final SpUsageMapper usageMapper;
    private final SpStockLogMapper stockLogMapper;
    private final SysUserMapper userMapper;

    @Override
    public PageResult<PartVO> page(PartQuery query) {
        var wrapper = Wrappers.<SpPart>lambdaQuery();
        if (hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(SpPart::getName, keyword)
                    .or().like(SpPart::getPartNo, keyword)
                    .or().like(SpPart::getSpec, keyword));
        }
        if (Boolean.TRUE.equals(query.getLowStock())) {
            wrapper.apply("stock_qty <= safety_stock");
        }
        wrapper.orderByAsc(SpPart::getPartNo);
        Page<SpPart> page = partMapper.selectPage(
                new Page<>(query.normalizedPageNum(), query.normalizedPageSize()), wrapper);
        return PageResult.of(page.getRecords().stream().map(this::toVO).toList(),
                page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public PartVO detail(Long id) {
        return toVO(requirePart(id));
    }

    @Override
    @Transactional
    public PartVO create(PartCreateDTO dto) {
        int stock = dto.getStockQty() == null ? 0 : dto.getStockQty();
        SpPart part = new SpPart();
        part.setName(dto.getName().trim());
        part.setSpec(dto.getSpec());
        part.setUnit(hasText(dto.getUnit()) ? dto.getUnit().trim() : "个");
        part.setPrice(dto.getPrice() == null ? BigDecimal.ZERO : dto.getPrice());
        part.setStockQty(stock);
        part.setSafetyStock(dto.getSafetyStock() == null ? 0 : dto.getSafetyStock());
        part.setDeleted(0);
        insertWithNo(part);

        if (stock > 0) {
            writeLog(part.getId(), TYPE_IN, stock, 0, stock, null, UserContext.userId(), "初始库存");
        }
        log.info("[spare] 新增备件 {} {}，初始库存 {}", part.getPartNo(), part.getName(), stock);
        return toVO(part);
    }

    @Override
    @Transactional
    public PartVO update(Long id, PartUpdateDTO dto) {
        SpPart part = requirePart(id);
        part.setName(dto.getName().trim());
        part.setSpec(dto.getSpec());
        part.setUnit(hasText(dto.getUnit()) ? dto.getUnit().trim() : part.getUnit());
        part.setPrice(dto.getPrice());
        part.setSafetyStock(dto.getSafetyStock() == null ? 0 : dto.getSafetyStock());
        // updateById 会带上 @TableLogic 条件；这里显式不清空 stockQty（改价不改库存）
        SpPart patch = new SpPart();
        patch.setId(part.getId());
        patch.setName(part.getName());
        patch.setSpec(part.getSpec());
        patch.setUnit(part.getUnit());
        patch.setPrice(part.getPrice());
        patch.setSafetyStock(part.getSafetyStock());
        partMapper.updateById(patch);
        return toVO(requirePart(id));
    }

    @Override
    @Transactional
    public void delete(Long id) {
        requirePart(id);
        Long used = usageMapper.selectCount(Wrappers.<SpUsage>lambdaQuery().eq(SpUsage::getPartId, id));
        if (used != null && used > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该备件已有领用记录，不能删除");
        }
        partMapper.deleteById(id);
        log.info("[spare] 逻辑删除备件 {}", id);
    }

    @Override
    @Transactional
    public PartVO stockAdjust(Long id, StockAdjustDTO dto) {
        SpPart part = requirePart(id);
        String type = dto.getChangeType() == null ? "" : dto.getChangeType().trim().toUpperCase();
        int quantity = dto.getQuantity() == null ? 0 : dto.getQuantity();
        int delta;
        if (TYPE_IN.equals(type)) {
            if (quantity <= 0) {
                throw new BizException(ErrorCode.BAD_REQUEST, "入库数量必须大于 0");
            }
            delta = quantity;
        } else if (TYPE_ADJUST.equals(type)) {
            if (quantity == 0) {
                throw new BizException(ErrorCode.BAD_REQUEST, "调整数量不能为 0");
            }
            delta = quantity;
        } else {
            throw new BizException(ErrorCode.BAD_REQUEST, "调整类型仅支持 IN / ADJUST");
        }

        int before = part.getStockQty() == null ? 0 : part.getStockQty();
        int rows = partMapper.adjust(id, delta);
        if (rows != 1) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "调整后库存不能为负：当前库存 " + before + "，本次调整 " + delta);
        }
        int after = before + delta;
        writeLog(id, type, Math.abs(delta), before, after, null, UserContext.userId(),
                hasText(dto.getRemark()) ? dto.getRemark() : (TYPE_IN.equals(type) ? "采购入库" : "库存调整"));
        log.info("[spare] 备件 {} 库存 {} -> {}（{}）", part.getPartNo(), before, after, type);
        return toVO(requirePart(id));
    }

    @Override
    public PageResult<StockLogVO> logs(Long partId, PageQuery query) {
        SpPart part = requirePart(partId);
        Page<SpStockLog> page = stockLogMapper.selectPage(
                new Page<>(query.normalizedPageNum(), query.normalizedPageSize()),
                Wrappers.<SpStockLog>lambdaQuery()
                        .eq(SpStockLog::getPartId, partId)
                        .orderByDesc(SpStockLog::getId));
        List<Long> operatorIds = page.getRecords().stream().map(SpStockLog::getOperatorId)
                .filter(java.util.Objects::nonNull).distinct().toList();
        Map<Long, SysUser> users = operatorIds.isEmpty() ? Map.of()
                : userMapper.selectBatchIds(operatorIds).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity(), (a, b) -> a));
        List<StockLogVO> rows = page.getRecords().stream().map(row -> StockLogVO.builder()
                .id(row.getId())
                .partId(row.getPartId())
                .partName(part.getName())
                .changeType(row.getChangeType())
                .changeTypeLabel(changeTypeLabel(row.getChangeType()))
                .quantity(row.getQuantity())
                .beforeQty(row.getBeforeQty())
                .afterQty(row.getAfterQty())
                .refId(row.getRefId())
                .operatorId(row.getOperatorId())
                .operatorName(nameOf(users, row.getOperatorId()))
                .remark(row.getRemark())
                .createdAt(row.getCreatedAt())
                .build()).toList();
        return PageResult.of(rows, page.getTotal(), page.getCurrent(), page.getSize());
    }

    // ------------------------------------------------------------------ 内部

    private void insertWithNo(SpPart part) {
        for (int attempt = 0; attempt < MAX_NO_ATTEMPTS; attempt++) {
            String maxNo = partMapper.selectMaxNo("PJ-");
            int next = 1;
            if (maxNo != null && maxNo.length() > 3) {
                try {
                    next = Integer.parseInt(maxNo.substring(3)) + 1;
                } catch (NumberFormatException ex) {
                    throw new IllegalStateException("已有备件编号格式非法：" + maxNo, ex);
                }
            }
            part.setPartNo(String.format("PJ-%04d", next));
            try {
                partMapper.insert(part);
                return;
            } catch (DuplicateKeyException ex) {
                // 并发下被抢号，重试
            }
        }
        throw new BizException(ErrorCode.CONFLICT, "备件编号生成冲突，请重试");
    }

    private void writeLog(Long partId, String changeType, int quantity, int before, int after,
                          Long refId, Long operatorId, String remark) {
        SpStockLog logRow = new SpStockLog();
        logRow.setPartId(partId);
        logRow.setChangeType(changeType);
        logRow.setQuantity(quantity);
        logRow.setBeforeQty(before);
        logRow.setAfterQty(after);
        logRow.setRefId(refId);
        logRow.setOperatorId(operatorId == null ? 0L : operatorId);
        logRow.setRemark(remark);
        logRow.setCreatedAt(LocalDateTime.now());
        stockLogMapper.insert(logRow);
    }

    private SpPart requirePart(Long id) {
        SpPart part = partMapper.selectById(id);
        if (part == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "备件不存在");
        }
        return part;
    }

    private PartVO toVO(SpPart part) {
        return PartVO.builder()
                .id(part.getId())
                .partNo(part.getPartNo())
                .name(part.getName())
                .spec(part.getSpec())
                .unit(part.getUnit())
                .price(part.getPrice() == null ? BigDecimal.ZERO
                        : part.getPrice().setScale(2, RoundingMode.HALF_UP))
                .stockQty(part.getStockQty())
                .safetyStock(part.getSafetyStock())
                .lowStock(part.lowStock())
                .createdAt(part.getCreatedAt())
                .updatedAt(part.getUpdatedAt())
                .build();
    }

    private String changeTypeLabel(String changeType) {
        return switch (changeType == null ? "" : changeType) {
            case TYPE_IN -> "入库";
            case TYPE_OUT -> "领用出库";
            case TYPE_ADJUST -> "库存调整";
            default -> changeType;
        };
    }

    private String nameOf(Map<Long, SysUser> users, Long id) {
        if (id == null) {
            return null;
        }
        SysUser user = users.get(id);
        return user == null ? null : user.getRealName();
    }

    private boolean hasText(String value) {
        return value != null && !value.isBlank();
    }
}
