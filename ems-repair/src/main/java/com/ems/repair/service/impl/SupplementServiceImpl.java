package com.ems.repair.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ems.common.api.ErrorCode;
import com.ems.common.api.PageResult;
import com.ems.common.context.UserContext;
import com.ems.common.enums.EquipmentStatus;
import com.ems.common.enums.SupplementStatus;
import com.ems.common.enums.WorkOrderAction;
import com.ems.common.enums.WorkOrderStatus;
import com.ems.common.exception.BizException;
import com.ems.common.no.NoGenerator;
import com.ems.common.security.LoginUser;
import com.ems.equipment.entity.EqEquipment;
import com.ems.equipment.mapper.EqEquipmentMapper;
import com.ems.repair.dto.SupplementCreateDTO;
import com.ems.repair.dto.SupplementQuery;
import com.ems.repair.entity.RpRequest;
import com.ems.repair.entity.RpSupplement;
import com.ems.repair.entity.RpWorkOrder;
import com.ems.repair.entity.RpWorkOrderLog;
import com.ems.repair.mapper.RpRequestMapper;
import com.ems.repair.mapper.RpSupplementMapper;
import com.ems.repair.mapper.RpWorkOrderLogMapper;
import com.ems.repair.mapper.RpWorkOrderMapper;
import com.ems.repair.service.NotifyService;
import com.ems.repair.service.SupplementService;
import com.ems.repair.support.RepairSupport;
import com.ems.repair.vo.SupplementVO;
import com.ems.system.entity.SysDepartment;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysDepartmentMapper;
import com.ems.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * 补充报修实现（《开发文档》6.4）。
 * 不创建工单、不占用设备锁、不改原工单状态与 assigned_at；同意权归主报修人，超时 4h 或主报修人停用后可代行。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SupplementServiceImpl implements SupplementService {

    private static final Duration PROXY_THRESHOLD = Duration.ofHours(4);

    private final RpSupplementMapper supplementMapper;
    private final RpWorkOrderMapper workOrderMapper;
    private final RpRequestMapper requestMapper;
    private final RpWorkOrderLogMapper logMapper;
    private final EqEquipmentMapper equipmentMapper;
    private final SysUserMapper userMapper;
    private final SysDepartmentMapper departmentMapper;
    private final NotifyService notifyService;

    private final NoGenerator noGenerator = new NoGenerator();

    @Override
    @Transactional
    public SupplementVO create(SupplementCreateDTO dto) {
        LoginUser user = UserContext.require();
        RpWorkOrder order = requireOrder(dto.getWorkOrderId());
        WorkOrderStatus orderStatus = statusOf(order);
        if (orderStatus.isTerminal()) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "原工单已「" + orderStatus.getLabel() + "」，请走正常报修流程");
        }
        EqEquipment equipment = equipmentMapper.selectById(order.getEquipmentId());
        if (equipment == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "设备不存在");
        }
        if (EquipmentStatus.STOPPED.name().equals(equipment.getStatus())
                || EquipmentStatus.SCRAPPED.name().equals(equipment.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该设备已停用/报废，无法提交补充报修");
        }
        if (user.isOperator() && (user.deptId() == null || !user.deptId().equals(order.getDeptId()))) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能为本车间设备提交补充报修");
        }
        RpRequest request = order.getRequestId() == null ? null : requestMapper.selectById(order.getRequestId());
        if (request == null) {
            throw new BizException(ErrorCode.BAD_REQUEST, "原报修单不存在，无法提交补充报修");
        }

        LocalDateTime now = LocalDateTime.now();
        RpSupplement supplement = new RpSupplement();
        supplement.setRequestId(request.getId());
        supplement.setWorkOrderId(order.getId());
        supplement.setEquipmentId(order.getEquipmentId());
        supplement.setDeptId(order.getDeptId());
        supplement.setApplicantId(user.userId());
        supplement.setSupplementDesc(dto.getSupplementDesc().trim());
        supplement.setPhotos(RepairSupport.toPhotosJson(dto.getPhotos()));
        supplement.setStatus(SupplementStatus.PENDING_APPROVAL.name());
        supplement.setIsProxy(0);
        supplement.setCreatedAt(now);
        noGenerator.generate("BC", now.toLocalDate(), supplementMapper::selectMaxNo, no -> {
            supplement.setSupplementNo(no);
            supplementMapper.insert(supplement);
        });

        if (!user.userId().equals(request.getReporterId())) {
            notifyService.send(List.of(request.getReporterId()), "SUPPLEMENT_SUBMITTED", "补充报修待确认",
                    userName(user.userId()) + " 申请补充报修设备 " + equipment.getName() + "，请确认",
                    "SUPPLEMENT", supplement.getId());
        }
        log.info("[supplement] {} 提交补充报修 {}（工单 {}）", user.userId(), supplement.getSupplementNo(),
                order.getOrderNo());
        return toVO(supplement, loadContext(List.of(supplement)), UserContext.require());
    }

    @Override
    public PageResult<SupplementVO> page(SupplementQuery query) {
        LoginUser user = UserContext.require();
        var wrapper = Wrappers.<RpSupplement>lambdaQuery();
        if (user.isAdmin() || user.isEquipManager()) {
            // 全量
        } else if (user.isTechnician()) {
            List<Long> orderIds = workOrderMapper.selectList(Wrappers.<RpWorkOrder>lambdaQuery()
                            .eq(RpWorkOrder::getAssigneeId, user.userId()))
                    .stream().map(RpWorkOrder::getId).toList();
            if (orderIds.isEmpty()) {
                wrapper.eq(RpSupplement::getApplicantId, user.userId());
            } else {
                wrapper.and(w -> w.eq(RpSupplement::getApplicantId, user.userId())
                        .or().in(RpSupplement::getWorkOrderId, orderIds));
            }
        } else if (user.deptId() != null) {
            wrapper.eq(RpSupplement::getDeptId, user.deptId());
        } else {
            wrapper.eq(RpSupplement::getDeptId, -1L);
        }
        if (query.getStatus() != null && !query.getStatus().isBlank()) {
            wrapper.eq(RpSupplement::getStatus, query.getStatus().trim());
        }
        if (query.getWorkOrderId() != null) {
            wrapper.eq(RpSupplement::getWorkOrderId, query.getWorkOrderId());
        }
        if (query.getApplicantId() != null) {
            wrapper.eq(RpSupplement::getApplicantId, query.getApplicantId());
        }
        if (query.getKeyword() != null && !query.getKeyword().isBlank()) {
            String keyword = query.getKeyword().trim();
            wrapper.and(w -> w.like(RpSupplement::getSupplementNo, keyword)
                    .or().like(RpSupplement::getSupplementDesc, keyword));
        }
        wrapper.orderByDesc(RpSupplement::getId);
        Page<RpSupplement> page = supplementMapper.selectPage(
                new Page<>(query.normalizedPageNum(), query.normalizedPageSize()), wrapper);
        Context ctx = loadContext(page.getRecords());
        List<SupplementVO> rows = page.getRecords().stream().map(row -> toVO(row, ctx, user)).toList();
        return PageResult.of(rows, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public List<SupplementVO> pending() {
        LoginUser user = UserContext.require();
        List<RpSupplement> rows = supplementMapper.selectList(Wrappers.<RpSupplement>lambdaQuery()
                .eq(RpSupplement::getStatus, SupplementStatus.PENDING_APPROVAL.name())
                .orderByAsc(RpSupplement::getId));
        Context ctx = loadContext(rows);
        List<SupplementVO> result = new ArrayList<>();
        for (RpSupplement row : rows) {
            SupplementVO vo = toVO(row, ctx, user);
            // 主报修人待确认，或满足代行条件；申请人自己的单子不进入「待我处理」（无法自审）
            if (vo.isCanApprove() || (isReporter(row, ctx, user)
                    && !row.getApplicantId().equals(user.userId()))) {
                result.add(vo);
            }
        }
        return result;
    }

    @Override
    public SupplementVO detail(Long id) {
        RpSupplement supplement = requireSupplement(id);
        LoginUser user = UserContext.require();
        ensureVisible(supplement, user);
        return toVO(supplement, loadContext(List.of(supplement)), user);
    }

    @Override
    @Transactional
    public SupplementVO approve(Long id) {
        RpSupplement supplement = requireSupplement(id);
        LoginUser user = UserContext.require();
        requirePending(supplement);
        if (user.userId().equals(supplement.getApplicantId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "申请人不能同意自己的补充报修");
        }
        RpRequest request = requireRequest(supplement.getRequestId());
        RpWorkOrder order = requireOrder(supplement.getWorkOrderId());
        boolean reporter = user.userId().equals(request.getReporterId());
        boolean proxy = false;
        if (!reporter) {
            if (!proxyAllowed(supplement, request, LocalDateTime.now()) || !proxyActor(user, order.getDeptId())) {
                throw new BizException(ErrorCode.FORBIDDEN, "只有主报修人可同意该补充报修");
            }
            proxy = true;
        }

        LocalDateTime now = LocalDateTime.now();
        supplement.setStatus(SupplementStatus.MERGED.name());
        supplement.setApprovedBy(user.userId());
        supplement.setApprovedAt(now);
        supplement.setIsProxy(proxy ? 1 : 0);
        updateOrConflict(supplement);

        String reporterName = userName(request.getReporterId());
        String remark = "并入补充报修 " + supplement.getSupplementNo()
                + (proxy ? "（代 " + reporterName + " 同意）" : "");
        writeLog(order.getId(), WorkOrderAction.SUPPLEMENT_MERGE, order.getStatus(), order.getStatus(),
                user.userId(), remark);

        String equipmentName = equipmentName(supplement.getEquipmentId());
        String content = "设备 " + equipmentName + " 的补充报修（" + supplement.getSupplementNo() + "）已并入工单"
                + (proxy ? "（由 " + userName(user.userId()) + " 代行同意）" : "");
        List<Long> receivers = new ArrayList<>();
        if (order.getAssigneeId() != null) {
            receivers.add(order.getAssigneeId());
        }
        receivers.add(supplement.getApplicantId());
        notifyService.send(receivers, "SUPPLEMENT_MERGED", "补充报修已并入", content,
                "SUPPLEMENT", supplement.getId());
        log.info("[supplement] {} 已并入工单 {}（proxy={}）", supplement.getSupplementNo(), order.getOrderNo(), proxy);
        return toVO(supplement, loadContext(List.of(supplement)), user);
    }

    @Override
    @Transactional
    public SupplementVO reject(Long id, String reason) {
        RpSupplement supplement = requireSupplement(id);
        LoginUser user = UserContext.require();
        requirePending(supplement);
        if (reason == null || reason.isBlank()) {
            throw new BizException(ErrorCode.BAD_REQUEST, "请填写驳回原因");
        }
        if (user.userId().equals(supplement.getApplicantId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "申请人不能审批自己的补充报修");
        }
        RpRequest request = requireRequest(supplement.getRequestId());
        RpWorkOrder order = requireOrder(supplement.getWorkOrderId());
        boolean reporter = user.userId().equals(request.getReporterId());
        boolean proxy = false;
        if (!reporter) {
            if (!proxyAllowed(supplement, request, LocalDateTime.now()) || !proxyActor(user, order.getDeptId())) {
                throw new BizException(ErrorCode.FORBIDDEN, "只有主报修人可拒绝该补充报修");
            }
            proxy = true;
        }

        supplement.setStatus(SupplementStatus.REJECTED.name());
        supplement.setApprovedBy(user.userId());
        supplement.setApprovedAt(LocalDateTime.now());
        supplement.setIsProxy(proxy ? 1 : 0);
        supplement.setRejectReason(reason.trim());
        updateOrConflict(supplement);

        notifyService.send(List.of(supplement.getApplicantId()), "SUPPLEMENT_REJECTED", "补充报修未获同意",
                "您对设备 " + equipmentName(supplement.getEquipmentId()) + " 的补充报修（"
                        + supplement.getSupplementNo() + "）未获同意："
                        + (proxy ? "由 " + userName(user.userId()) + " 代行处理，" : "") + reason.trim(),
                "SUPPLEMENT", supplement.getId());
        log.info("[supplement] {} 被拒绝：{}", supplement.getSupplementNo(), reason);
        return toVO(supplement, loadContext(List.of(supplement)), user);
    }

    @Override
    @Transactional
    public SupplementVO withdraw(Long id) {
        RpSupplement supplement = requireSupplement(id);
        LoginUser user = UserContext.require();
        if (!user.userId().equals(supplement.getApplicantId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "只能撤回本人提交的补充报修");
        }
        requirePending(supplement);
        supplement.setStatus(SupplementStatus.WITHDRAWN.name());
        updateOrConflict(supplement);
        log.info("[supplement] {} 已由申请人撤回", supplement.getSupplementNo());
        return toVO(supplement, loadContext(List.of(supplement)), user);
    }

    // ------------------------------------------------------------------ 内部

    private void requirePending(RpSupplement supplement) {
        if (!SupplementStatus.PENDING_APPROVAL.name().equals(supplement.getStatus())) {
            throw new BizException(ErrorCode.BAD_REQUEST,
                    "当前补充报修状态为「" + RepairSupport.supplementStatusLabel(supplement.getStatus())
                            + "」，无法执行该操作");
        }
    }

    private void updateOrConflict(RpSupplement supplement) {
        int rows = supplementMapper.updateById(supplement);
        if (rows != 1) {
            throw new BizException(ErrorCode.CONFLICT, "补充报修已被他人更新，请刷新后重试");
        }
    }

    private boolean isReporter(RpSupplement supplement, Context ctx, LoginUser user) {
        RpRequest request = ctx.requests.get(supplement.getRequestId());
        return request != null && user.userId().equals(request.getReporterId());
    }

    /** 代行条件：主报修人已停用/不存在，或待处理超 4 小时（《开发文档》6.4 第 6 条）。 */
    private boolean proxyAllowed(RpSupplement supplement, RpRequest request, LocalDateTime now) {
        SysUser reporter = request == null || request.getReporterId() == null ? null
                : userMapper.selectById(request.getReporterId());
        if (reporter == null || !Integer.valueOf(1).equals(reporter.getStatus())) {
            return true;
        }
        return supplement.getCreatedAt() != null
                && Duration.between(supplement.getCreatedAt(), now).compareTo(PROXY_THRESHOLD) >= 0;
    }

    /** 谁可以代行：本车间主管、设备管理员、系统管理员。 */
    private boolean proxyActor(LoginUser user, Long deptId) {
        if (user.isAdmin() || user.isEquipManager()) {
            return true;
        }
        return user.supervisor() && deptId != null && deptId.equals(user.deptId());
    }

    private void ensureVisible(RpSupplement supplement, LoginUser user) {
        if (user.hasGlobalDataScope()) {
            return;
        }
        if (user.userId().equals(supplement.getApplicantId())) {
            return;
        }
        if (user.isTechnician()) {
            RpWorkOrder order = workOrderMapper.selectById(supplement.getWorkOrderId());
            if (order != null && user.userId().equals(order.getAssigneeId())) {
                return;
            }
            throw new BizException(ErrorCode.FORBIDDEN, "无权查看他人的补充报修");
        }
        if (user.deptId() != null && user.deptId().equals(supplement.getDeptId())) {
            return;
        }
        throw new BizException(ErrorCode.FORBIDDEN, "无权查看其他车间的补充报修");
    }

    private RpSupplement requireSupplement(Long id) {
        RpSupplement supplement = supplementMapper.selectById(id);
        if (supplement == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "补充报修不存在");
        }
        return supplement;
    }

    private RpWorkOrder requireOrder(Long id) {
        RpWorkOrder order = workOrderMapper.selectById(id);
        if (order == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "工单不存在");
        }
        return order;
    }

    private RpRequest requireRequest(Long id) {
        RpRequest request = id == null ? null : requestMapper.selectById(id);
        if (request == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "报修单不存在");
        }
        return request;
    }

    private WorkOrderStatus statusOf(RpWorkOrder order) {
        try {
            return WorkOrderStatus.valueOf(order.getStatus());
        } catch (IllegalArgumentException ex) {
            throw new BizException(ErrorCode.INTERNAL_ERROR, "工单状态数据异常：" + order.getStatus());
        }
    }

    private void writeLog(Long orderId, WorkOrderAction action, String from, String to, Long operatorId,
                          String remark) {
        RpWorkOrderLog row = new RpWorkOrderLog();
        row.setWorkOrderId(orderId);
        row.setAction(action.name());
        row.setFromStatus(from);
        row.setToStatus(to);
        row.setOperatorId(operatorId);
        row.setRemark(remark);
        logMapper.insert(row);
    }

    private String equipmentName(Long equipmentId) {
        EqEquipment equipment = equipmentMapper.selectById(equipmentId);
        return equipment == null ? "（未知设备）" : equipment.getName();
    }

    private String userName(Long userId) {
        if (userId == null) {
            return null;
        }
        SysUser user = userMapper.selectById(userId);
        return user == null ? null : user.getRealName();
    }

    // ------------------------------------------------------------------ 装配

    private Context loadContext(List<RpSupplement> rows) {
        Context ctx = new Context();
        if (rows.isEmpty()) {
            return ctx;
        }
        ctx.orders = workOrderMapper.selectBatchIds(rows.stream().map(RpSupplement::getWorkOrderId)
                        .distinct().toList())
                .stream().collect(Collectors.toMap(RpWorkOrder::getId, Function.identity(), (a, b) -> a));
        ctx.requests = requestMapper.selectBatchIds(rows.stream().map(RpSupplement::getRequestId)
                        .filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(RpRequest::getId, Function.identity(), (a, b) -> a));
        ctx.equipments = equipmentMapper.selectBatchIds(rows.stream().map(RpSupplement::getEquipmentId)
                        .distinct().toList())
                .stream().collect(Collectors.toMap(EqEquipment::getId, Function.identity(), (a, b) -> a));
        ctx.departments = departmentMapper.selectList(null).stream()
                .collect(Collectors.toMap(SysDepartment::getId, Function.identity(), (a, b) -> a));
        List<Long> userIds = new ArrayList<>();
        rows.forEach(row -> {
            userIds.add(row.getApplicantId());
            userIds.add(row.getApprovedBy());
        });
        ctx.requests.values().forEach(request -> userIds.add(request.getReporterId()));
        ctx.users = userMapper.selectBatchIds(userIds.stream().filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(SysUser::getId, Function.identity(), (a, b) -> a));
        return ctx;
    }

    private SupplementVO toVO(RpSupplement supplement, Context ctx, LoginUser user) {
        RpWorkOrder order = ctx.orders.get(supplement.getWorkOrderId());
        RpRequest request = ctx.requests.get(supplement.getRequestId());
        EqEquipment equipment = ctx.equipments.get(supplement.getEquipmentId());
        SysDepartment department = ctx.departments.get(supplement.getDeptId());
        SysUser applicant = ctx.users.get(supplement.getApplicantId());
        SysUser approvedBy = supplement.getApprovedBy() == null ? null : ctx.users.get(supplement.getApprovedBy());
        SysUser reporter = request == null ? null : ctx.users.get(request.getReporterId());

        boolean pending = SupplementStatus.PENDING_APPROVAL.name().equals(supplement.getStatus());
        boolean reporterMe = request != null && user.userId().equals(request.getReporterId());
        boolean proxyOk = pending && proxyAllowed(supplement, request, LocalDateTime.now())
                && order != null && proxyActor(user, order.getDeptId());
        boolean applicantMe = user.userId().equals(supplement.getApplicantId());
        boolean canApprove = pending && !applicantMe && (reporterMe || proxyOk);

        String pendingReason = null;
        if (pending) {
            if (reporterMe && !applicantMe) {
                pendingReason = "待您确认";
            } else if (proxyOk && !applicantMe) {
                SysUser reporterUser = reporter;
                pendingReason = reporterUser != null && !Integer.valueOf(1).equals(reporterUser.getStatus())
                        ? "主报修人已停用，可代行同意"
                        : "已超 4 小时未处理，可代行同意";
            }
        }
        return SupplementVO.builder()
                .id(supplement.getId())
                .supplementNo(supplement.getSupplementNo())
                .workOrderId(supplement.getWorkOrderId())
                .orderNo(order == null ? null : order.getOrderNo())
                .orderStatus(order == null ? null : order.getStatus())
                .orderStatusLabel(order == null ? null : RepairSupport.statusLabel(order.getStatus()))
                .equipmentId(supplement.getEquipmentId())
                .equipmentCode(equipment == null ? null : equipment.getCode())
                .equipmentName(equipment == null ? null : equipment.getName())
                .deptId(supplement.getDeptId())
                .deptName(department == null ? null : department.getName())
                .applicantId(supplement.getApplicantId())
                .applicantName(applicant == null ? null : applicant.getRealName())
                .reporterId(request == null ? null : request.getReporterId())
                .reporterName(reporter == null ? null : reporter.getRealName())
                .supplementDesc(supplement.getSupplementDesc())
                .photos(RepairSupport.parsePhotos(supplement.getPhotos()))
                .status(supplement.getStatus())
                .statusLabel(RepairSupport.supplementStatusLabel(supplement.getStatus()))
                .approvedBy(supplement.getApprovedBy())
                .approvedByName(approvedBy == null ? null : approvedBy.getRealName())
                .approvedAt(supplement.getApprovedAt())
                .isProxy(supplement.getIsProxy() != null && supplement.getIsProxy() == 1)
                .rejectReason(supplement.getRejectReason())
                .createdAt(supplement.getCreatedAt())
                .pendingReason(pendingReason)
                .canApprove(canApprove)
                .canReject(canApprove)
                .canWithdraw(pending && applicantMe)
                .build();
    }

    private static final class Context {
        private Map<Long, RpWorkOrder> orders = Map.of();
        private Map<Long, RpRequest> requests = Map.of();
        private Map<Long, EqEquipment> equipments = Map.of();
        private Map<Long, SysDepartment> departments = Map.of();
        private Map<Long, SysUser> users = Map.of();
    }
}
