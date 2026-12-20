package com.ems.spare.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ems.common.api.ErrorCode;
import com.ems.common.api.PageResult;
import com.ems.common.context.UserContext;
import com.ems.common.exception.BizException;
import com.ems.common.security.LoginUser;
import com.ems.spare.dto.UsageCreateDTO;
import com.ems.spare.dto.UsageQuery;
import com.ems.spare.entity.SpPart;
import com.ems.spare.entity.SpStockLog;
import com.ems.spare.entity.SpUsage;
import com.ems.spare.mapper.SpPartMapper;
import com.ems.spare.mapper.SpStockLogMapper;
import com.ems.spare.mapper.SpUsageMapper;
import com.ems.spare.service.SpareUsageService;
import com.ems.spare.spi.SpareOrderPort;
import com.ems.spare.vo.UsageVO;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 备件领用实现（《03》8、《开发文档》6.9）。
 * 库存扣减用 `stock_qty >= qty` 的单条 UPDATE，影响 0 行即库存不足——先查后改在并发下会超卖。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SpareUsageServiceImpl implements SpareUsageService {

    private final SpPartMapper partMapper;
    private final SpUsageMapper usageMapper;
    private final SpStockLogMapper stockLogMapper;
    private final SysUserMapper userMapper;
    private final SpareOrderPort orderPort;

    @Override
    @Transactional
    public UsageVO create(UsageCreateDTO dto) {
        LoginUser user = UserContext.require();
        if (!user.isTechnician()) {
            throw new BizException(ErrorCode.FORBIDDEN, "仅技术员可领用备件");
        }
        orderPort.assertUsableForUsage(dto.getWorkOrderId(), user.userId());

        SpPart part = partMapper.selectById(dto.getPartId());
        if (part == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "备件不存在");
        }
        int quantity = dto.getQuantity();
        int before = part.getStockQty() == null ? 0 : part.getStockQty();
        int rows = partMapper.deduct(part.getId(), quantity);
        if (rows != 1) {
            int current = partMapper.selectStock(part.getId()) == null ? 0 : partMapper.selectStock(part.getId());
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "库存不足：" + part.getName() + " 当前库存 " + current + "，申请数量 " + quantity);
        }
        int after = before - quantity;

        BigDecimal price = part.getPrice() == null ? BigDecimal.ZERO : part.getPrice();
        BigDecimal amount = price.multiply(BigDecimal.valueOf(quantity)).setScale(2, RoundingMode.HALF_UP);
        SpUsage usage = new SpUsage();
        usage.setWorkOrderId(dto.getWorkOrderId());
        usage.setPartId(part.getId());
        usage.setQuantity(quantity);
        usage.setUnitPrice(price);
        usage.setAmount(amount);
        usage.setUsedBy(user.userId());
        usage.setUsedAt(LocalDateTime.now());
        usageMapper.insert(usage);

        SpStockLog logRow = new SpStockLog();
        logRow.setPartId(part.getId());
        logRow.setChangeType("OUT");
        logRow.setQuantity(quantity);
        logRow.setBeforeQty(before);
        logRow.setAfterQty(after);
        logRow.setRefId(usage.getId());
        logRow.setOperatorId(user.userId());
        logRow.setRemark("工单领用");
        logRow.setCreatedAt(LocalDateTime.now());
        stockLogMapper.insert(logRow);

        log.info("[spare] 领用 {} × {}（工单 {}），库存 {} -> {}",
                part.getName(), quantity, dto.getWorkOrderId(), before, after);
        return UsageVO.builder()
                .id(usage.getId())
                .workOrderId(usage.getWorkOrderId())
                .partId(part.getId())
                .partNo(part.getPartNo())
                .partName(part.getName())
                .spec(part.getSpec())
                .unit(part.getUnit())
                .quantity(quantity)
                .unitPrice(price.setScale(2, RoundingMode.HALF_UP))
                .amount(amount)
                .usedBy(user.userId())
                .usedAt(usage.getUsedAt())
                .build();
    }

    @Override
    public PageResult<UsageVO> page(UsageQuery query) {
        LoginUser user = UserContext.require();
        var wrapper = Wrappers.<SpUsage>lambdaQuery();
        if (!user.hasGlobalDataScope()) {
            wrapper.eq(SpUsage::getUsedBy, user.userId());
        }
        if (query.getWorkOrderId() != null) {
            wrapper.eq(SpUsage::getWorkOrderId, query.getWorkOrderId());
        }
        if (query.getPartId() != null) {
            wrapper.eq(SpUsage::getPartId, query.getPartId());
        }
        if (query.getStartDate() != null) {
            wrapper.ge(SpUsage::getUsedAt, query.getStartDate().atStartOfDay());
        }
        if (query.getEndDate() != null) {
            wrapper.lt(SpUsage::getUsedAt, query.getEndDate().plusDays(1).atStartOfDay());
        }
        wrapper.orderByDesc(SpUsage::getId);
        Page<SpUsage> page = usageMapper.selectPage(
                new Page<>(query.normalizedPageNum(), query.normalizedPageSize()), wrapper);
        return PageResult.of(assemble(page.getRecords()), page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public List<UsageVO> listByWorkOrder(Long workOrderId) {
        List<SpUsage> rows = usageMapper.selectList(Wrappers.<SpUsage>lambdaQuery()
                .eq(SpUsage::getWorkOrderId, workOrderId)
                .orderByAsc(SpUsage::getId));
        return assemble(rows);
    }

    // ------------------------------------------------------------------ 内部

    private List<UsageVO> assemble(List<SpUsage> usages) {
        if (usages.isEmpty()) {
            return List.of();
        }
        Map<Long, SpPart> parts = partMapper.selectBatchIds(usages.stream().map(SpUsage::getPartId)
                        .distinct().toList())
                .stream().collect(Collectors.toMap(SpPart::getId, Function.identity(), (a, b) -> a));
        Map<Long, SysUser> users = loadUsers(usages.stream().map(SpUsage::getUsedBy).distinct().toList());
        Map<Long, String> orderNos = orderPort.orderNos(usages.stream().map(SpUsage::getWorkOrderId)
                .distinct().toList());

        return usages.stream().map(usage -> {
            SpPart part = parts.get(usage.getPartId());
            SysUser usedBy = users.get(usage.getUsedBy());
            return UsageVO.builder()
                    .id(usage.getId())
                    .workOrderId(usage.getWorkOrderId())
                    .workOrderNo(orderNos.get(usage.getWorkOrderId()))
                    .partId(usage.getPartId())
                    .partNo(part == null ? null : part.getPartNo())
                    .partName(part == null ? null : part.getName())
                    .spec(part == null ? null : part.getSpec())
                    .unit(part == null ? null : part.getUnit())
                    .quantity(usage.getQuantity())
                    .unitPrice(usage.getUnitPrice())
                    .amount(usage.getAmount())
                    .usedBy(usage.getUsedBy())
                    .usedByName(usedBy == null ? null : usedBy.getRealName())
                    .usedAt(usage.getUsedAt())
                    .build();
        }).toList();
    }

    private Map<Long, SysUser> loadUsers(Collection<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return userMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity(), (a, b) -> a));
    }
}
