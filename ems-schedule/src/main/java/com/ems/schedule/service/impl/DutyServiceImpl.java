package com.ems.schedule.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ems.common.api.ErrorCode;
import com.ems.common.context.UserContext;
import com.ems.common.exception.BizException;
import com.ems.common.security.Role;
import com.ems.schedule.dto.DutyCopyDTO;
import com.ems.schedule.dto.DutyCreateDTO;
import com.ems.schedule.entity.SchDuty;
import com.ems.schedule.mapper.SchDutyMapper;
import com.ems.schedule.service.DutyService;
import com.ems.schedule.vo.DutyCopyVO;
import com.ems.schedule.vo.DutyVO;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 值班排班实现。技术员姓名在应用层批量装配，避免为一个人名引入跨模块 join SQL。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class DutyServiceImpl implements DutyService {

    private static final int WEEK_DAYS = 7;

    private final SchDutyMapper dutyMapper;
    private final SysUserMapper userMapper;

    @Override
    public List<DutyVO> range(LocalDate startDate, LocalDate endDate) {
        if (startDate == null || endDate == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请传入 startDate 与 endDate");
        }
        if (endDate.isBefore(startDate)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "结束日期不能早于开始日期");
        }
        if (startDate.plusDays(62).isBefore(endDate)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "查询区间不能超过 62 天");
        }
        return queryRange(startDate, endDate);
    }

    @Override
    public List<DutyVO> today() {
        LocalDate today = LocalDate.now();
        return queryRange(today, today);
    }

    @Override
    @Transactional
    public List<DutyVO> create(DutyCreateDTO dto) {
        LocalDate dutyDate = dto.getDutyDate();
        if (dutyDate.isBefore(LocalDate.now())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "过去日期只读，不能排班");
        }
        List<Long> technicianIds = new ArrayList<>(new LinkedHashSet<>(dto.getTechnicianIds()));
        Map<Long, SysUser> users = loadUsers(technicianIds);
        List<String> invalid = new ArrayList<>();
        for (Long id : technicianIds) {
            SysUser user = users.get(id);
            if (user == null) {
                invalid.add("ID " + id + "（不存在）");
            } else if (!Role.TECHNICIAN.name().equals(user.getRole())) {
                invalid.add(user.getRealName() + "（不是技术员）");
            } else if (!Integer.valueOf(1).equals(user.getStatus())) {
                invalid.add(user.getRealName() + "（已停用）");
            }
        }
        if (!invalid.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "以下人员不能排班：" + String.join("、", invalid));
        }

        List<SchDuty> existing = dutyMapper.selectList(Wrappers.<SchDuty>lambdaQuery()
                .eq(SchDuty::getDutyDate, dutyDate)
                .in(SchDuty::getTechnicianId, technicianIds));
        if (!existing.isEmpty()) {
            Map<Long, SysUser> existingUsers = loadUsers(
                    existing.stream().map(SchDuty::getTechnicianId).toList());
            String names = existing.stream()
                    .map(d -> existingUsers.containsKey(d.getTechnicianId())
                            ? existingUsers.get(d.getTechnicianId()).getRealName()
                            : "ID " + d.getTechnicianId())
                    .distinct()
                    .collect(Collectors.joining("、"));
            throw new BizException(ErrorCode.BAD_REQUEST, dutyDate + " 已有排班：" + names);
        }

        Long operator = UserContext.userId();
        for (Long technicianId : technicianIds) {
            SchDuty duty = new SchDuty();
            duty.setDutyDate(dutyDate);
            duty.setTechnicianId(technicianId);
            duty.setRemark(dto.getRemark());
            duty.setCreatedBy(operator);
            try {
                dutyMapper.insert(duty);
            } catch (DuplicateKeyException ex) {
                throw new BizException(ErrorCode.BAD_REQUEST, "该日期已有相同技术员的排班，请刷新后重试");
            }
        }
        log.info("[duty] 新增排班 {} 人 {} -> {}", technicianIds.size(), dutyDate, technicianIds);
        return queryRange(dutyDate, dutyDate);
    }

    @Override
    @Transactional
    public void delete(Long id) {
        SchDuty duty = dutyMapper.selectById(id);
        if (duty == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "排班记录不存在");
        }
        if (duty.getDutyDate().isBefore(LocalDate.now())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "过去日期只读，不能删除");
        }
        dutyMapper.deleteById(id);
        log.info("[duty] 删除排班 {}", id);
    }

    @Override
    @Transactional
    public DutyCopyVO copy(DutyCopyDTO dto) {
        LocalDate from = dto.getFromWeekStart();
        LocalDate to = dto.getToWeekStart();
        if (from.equals(to)) {
            throw new BizException(ErrorCode.BAD_REQUEST, "源周与目标周不能相同");
        }
        List<SchDuty> source = dutyMapper.selectList(Wrappers.<SchDuty>lambdaQuery()
                .between(SchDuty::getDutyDate, from, from.plusDays(WEEK_DAYS - 1)));
        if (source.isEmpty()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "源周没有排班记录，无法复制");
        }
        long offset = java.time.temporal.ChronoUnit.DAYS.between(from, to);
        Long operator = UserContext.userId();
        LocalDate today = LocalDate.now();
        int inserted = 0;
        int skipped = 0;
        for (SchDuty src : source) {
            LocalDate targetDate = src.getDutyDate().plusDays(offset);
            if (targetDate.isBefore(today)) {
                skipped++;
                continue;
            }
            SchDuty copy = new SchDuty();
            copy.setDutyDate(targetDate);
            copy.setTechnicianId(src.getTechnicianId());
            copy.setRemark(src.getRemark());
            copy.setCreatedBy(operator);
            try {
                dutyMapper.insert(copy);
                inserted++;
            } catch (DuplicateKeyException ex) {
                skipped++;
            }
        }
        log.info("[duty] 按周复制 {} -> {}：inserted={} skipped={}", from, to, inserted, skipped);
        return new DutyCopyVO(inserted, skipped);
    }

    @Override
    public List<Long> enabledTechnicianIds(LocalDate date) {
        List<SchDuty> duties = dutyMapper.selectList(Wrappers.<SchDuty>lambdaQuery()
                .eq(SchDuty::getDutyDate, date));
        if (duties.isEmpty()) {
            return List.of();
        }
        Map<Long, SysUser> users = loadUsers(duties.stream().map(SchDuty::getTechnicianId).distinct().toList());
        return duties.stream()
                .map(SchDuty::getTechnicianId)
                .distinct()
                .filter(id -> {
                    SysUser user = users.get(id);
                    return user != null
                            && Role.TECHNICIAN.name().equals(user.getRole())
                            && Integer.valueOf(1).equals(user.getStatus());
                })
                .sorted(Comparator.naturalOrder())
                .toList();
    }

    // ------------------------------------------------------------------ 内部

    private List<DutyVO> queryRange(LocalDate start, LocalDate end) {
        List<SchDuty> duties = dutyMapper.selectList(Wrappers.<SchDuty>lambdaQuery()
                .between(SchDuty::getDutyDate, start, end)
                .orderByAsc(SchDuty::getDutyDate)
                .orderByAsc(SchDuty::getTechnicianId));
        if (duties.isEmpty()) {
            return List.of();
        }
        Map<Long, SysUser> users = loadUsers(duties.stream().map(SchDuty::getTechnicianId).distinct().toList());
        LocalDate today = LocalDate.now();
        return duties.stream()
                .map(duty -> DutyVO.builder()
                        .id(duty.getId())
                        .dutyDate(duty.getDutyDate())
                        .technicianId(duty.getTechnicianId())
                        .technicianName(users.containsKey(duty.getTechnicianId())
                                ? users.get(duty.getTechnicianId()).getRealName()
                                : "ID " + duty.getTechnicianId())
                        .remark(duty.getRemark())
                        .editable(!duty.getDutyDate().isBefore(today))
                        .createdAt(duty.getCreatedAt())
                        .build())
                .toList();
    }

    private Map<Long, SysUser> loadUsers(List<Long> ids) {
        if (ids.isEmpty()) {
            return Map.of();
        }
        return userMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(SysUser::getId, Function.identity(), (a, b) -> a));
    }
}
