package com.ems.stat.service.impl;

import com.ems.common.api.ErrorCode;
import com.ems.common.context.UserContext;
import com.ems.common.exception.BizException;
import com.ems.common.security.LoginUser;
import com.ems.stat.dao.StatDao;
import com.ems.stat.dto.StatQuery;
import com.ems.stat.service.StatService;
import com.ems.stat.vo.FaultRowVO;
import com.ems.stat.vo.FaultStatVO;
import com.ems.stat.vo.FaultSummaryVO;
import com.ems.stat.vo.OverviewVO;
import com.ems.stat.vo.PartsRowVO;
import com.ems.stat.vo.PartsStatVO;
import com.ems.stat.vo.WorkloadRowVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * 统计口径实现（《开发文档》6.15）：
 * <ul>
 *   <li>仅 CLOSED 且 order_type='FAULT' 的工单计入故障，PM/补充报修/已取消不计；</li>
 *   <li>MTBF =（统计期时长 − 累计停机）÷ 故障次数，MTTR = Σ(completed_at − accepted_at) ÷ 故障次数，
 *       响应时长 = Σ(accepted_at − assigned_at) ÷ 故障次数；</li>
 *   <li>聚合到分类/车间时先按设备算运行时长再汇总，即「台数 × 统计期时长 − 该维度累计停机」；</li>
 *   <li>停机用分钟，MTBF/MTTR/响应时长/工时用小时保留 1 位小数，故障率保留 2 位小数；</li>
 *   <li>分母为 0 一律返回 null，前端显示「—」，避免出现 0 小时这种误导值。</li>
 * </ul>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class StatServiceImpl implements StatService {

    private static final BigDecimal MINUTES_PER_HOUR = BigDecimal.valueOf(60);
    private static final BigDecimal SECONDS_PER_HOUR = BigDecimal.valueOf(3600);

    private final StatDao statDao;

    @Override
    public OverviewVO overview() {
        return statDao.overview();
    }

    @Override
    public FaultStatVO fault(StatQuery query) {
        LocalDate start = startOf(query);
        LocalDate end = endOf(query);
        long periodMinutes = periodMinutes(start, end);

        List<StatDao.FaultRaw> raws = switch (dimensionOf(query)) {
            case CATEGORY -> statDao.faultByCategory(start, end, query.getDeptId(), query.getCategoryId());
            case DEPT -> statDao.faultByDept(start, end, query.getDeptId(), query.getCategoryId());
            default -> statDao.faultByEquipment(start, end, query.getDeptId(), query.getCategoryId());
        };

        List<FaultRowVO> rows = new ArrayList<>(raws.size());
        long totalFault = 0;
        long totalEquip = 0;
        long totalDowntime = 0;
        long totalRepairSeconds = 0;
        long totalResponseSeconds = 0;
        for (StatDao.FaultRaw raw : raws) {
            long runMinutes = raw.eqCount() * periodMinutes - raw.downtimeMinutes();
            rows.add(new FaultRowVO(
                    raw.dimId(), raw.name(), raw.code(), (int) raw.faultCount(),
                    ratio(BigDecimal.valueOf(raw.faultCount()), BigDecimal.valueOf(raw.eqCount()), 2),
                    (int) raw.downtimeMinutes(),
                    hours(runMinutes, MINUTES_PER_HOUR, raw.faultCount()),
                    hours(raw.repairSeconds(), SECONDS_PER_HOUR, raw.faultCount()),
                    hours(raw.responseSeconds(), SECONDS_PER_HOUR, raw.faultCount())));
            totalFault += raw.faultCount();
            totalEquip += raw.eqCount();
            totalDowntime += raw.downtimeMinutes();
            totalRepairSeconds += raw.repairSeconds();
            totalResponseSeconds += raw.responseSeconds();
        }

        long runMinutes = totalEquip * periodMinutes - totalDowntime;
        FaultSummaryVO summary = new FaultSummaryVO(
                (int) totalFault, (int) totalEquip,
                ratio(BigDecimal.valueOf(totalFault), BigDecimal.valueOf(totalEquip), 2),
                (int) totalDowntime,
                hours(totalRepairSeconds, SECONDS_PER_HOUR, totalFault),
                hours(runMinutes, MINUTES_PER_HOUR, totalFault),
                hours(totalResponseSeconds, SECONDS_PER_HOUR, totalFault));
        return new FaultStatVO(summary, rows);
    }

    @Override
    public List<WorkloadRowVO> workload(StatQuery query) {
        LocalDate start = startOf(query);
        LocalDate end = endOf(query);
        LoginUser me = UserContext.require();
        Long onlyUserId = me.isTechnician() ? me.userId() : null;
        Long deptId = me.isTechnician() ? null : query.getDeptId();
        List<WorkloadRowVO> rows = new ArrayList<>();
        for (StatDao.WorkloadRaw raw : statDao.workload(start, end, deptId, onlyUserId)) {
            rows.add(new WorkloadRowVO(raw.userId(), raw.userName(),
                    (int) raw.accepted(), (int) raw.completed(), (int) raw.closed(), (int) raw.rejected(),
                    raw.workHours() == null ? null : raw.workHours().setScale(1, RoundingMode.HALF_UP)));
        }
        return rows;
    }

    @Override
    public PartsStatVO parts(StatQuery query) {
        LocalDate start = startOf(query);
        LocalDate end = endOf(query);
        List<PartsRowVO> rows = new ArrayList<>();
        int totalQuantity = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        for (StatDao.PartsRaw raw : statDao.parts(start, end, query.getDeptId(), query.getCategoryId())) {
            BigDecimal amount = raw.amount() == null ? BigDecimal.ZERO
                    : raw.amount().setScale(2, RoundingMode.HALF_UP);
            rows.add(new PartsRowVO(raw.partId(), raw.partNo(), raw.partName(), raw.spec(), raw.unit(),
                    (int) raw.quantity(), amount));
            totalQuantity += (int) raw.quantity();
            totalAmount = totalAmount.add(amount);
        }
        int shortage = statDao.shortageOrderCount(start, end, query.getDeptId(), query.getCategoryId());
        return new PartsStatVO(
                new PartsStatVO.PartsSummaryVO(totalQuantity, totalAmount.setScale(2, RoundingMode.HALF_UP), shortage),
                rows);
    }

    // ------------------------------------------------------------------ 公共

    private enum Dimension {EQUIPMENT, CATEGORY, DEPT}

    private Dimension dimensionOf(StatQuery query) {
        String dim = query.getDimension();
        if (dim == null || dim.isBlank()) {
            return Dimension.EQUIPMENT;
        }
        try {
            return Dimension.valueOf(dim.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.BAD_REQUEST, "dimension 仅支持 EQUIPMENT / CATEGORY / DEPT");
        }
    }

    private LocalDate endOf(StatQuery query) {
        return query.getEndDate() == null ? LocalDate.now() : query.getEndDate();
    }

    private LocalDate startOf(StatQuery query) {
        LocalDate end = endOf(query);
        LocalDate start = query.getStartDate() == null ? end.minusDays(29) : query.getStartDate();
        if (start.isAfter(end)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "startDate 不能晚于 endDate");
        }
        return start;
    }

    private long periodMinutes(LocalDate start, LocalDate end) {
        return (ChronoUnit.DAYS.between(start, end) + 1) * 24 * 60;
    }

    private BigDecimal ratio(BigDecimal numerator, BigDecimal denominator, int scale) {
        if (denominator == null || denominator.signum() == 0) {
            return null;
        }
        return numerator.divide(denominator, scale, RoundingMode.HALF_UP);
    }

    private BigDecimal hours(long secondsOrMinutes, BigDecimal unitPerHour, long divisor) {
        if (divisor <= 0) {
            return null;
        }
        return BigDecimal.valueOf(secondsOrMinutes)
                .divide(unitPerHour, 4, RoundingMode.HALF_UP)
                .divide(BigDecimal.valueOf(divisor), 1, RoundingMode.HALF_UP);
    }
}
