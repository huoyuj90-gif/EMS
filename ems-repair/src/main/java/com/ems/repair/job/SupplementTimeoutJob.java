package com.ems.repair.job;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.ems.repair.entity.RpSupplement;
import com.ems.repair.mapper.RpSupplementMapper;
import com.ems.repair.service.NotifyService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;

/**
 * 补充报修超时巡检（《04》§10 定时任务表 / 《开发文档》6.4 / AC-14）。
 * <p>
 * 待同意超过 4 小时仍未处理时，通知本车间主管与全体设备管理员，他们可代主报修人处理。
 * 每 30 分钟巡检一次，同一单只提醒一次（notified_proxy_at 落库去重，任务重跑不会重复发信）。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SupplementTimeoutJob {

    private static final Duration TIMEOUT_THRESHOLD = Duration.ofHours(4);
    private static final String MSG_TYPE = "SUPPLEMENT_TIMEOUT";

    private final RpSupplementMapper supplementMapper;
    private final NotifyService notifyService;

    @Scheduled(cron = "0 */30 * * * *")
    public int notifyOverdue() {
        LocalDateTime deadline = LocalDateTime.now().minus(TIMEOUT_THRESHOLD);
        List<RpSupplement> overdue = supplementMapper.selectList(Wrappers.<RpSupplement>lambdaQuery()
                .eq(RpSupplement::getStatus, "PENDING_APPROVAL")
                .isNull(RpSupplement::getNotifiedProxyAt)
                .le(RpSupplement::getCreatedAt, deadline)
                .orderByAsc(RpSupplement::getId));
        if (overdue.isEmpty()) {
            return 0;
        }
        for (RpSupplement row : overdue) {
            String content = "补充报修（" + row.getSupplementNo() + "）已超过 4 小时未处理，"
                    + "您可代主报修人同意或拒绝";
            notifyService.sendToDeptSupervisors(row.getDeptId(), MSG_TYPE, "补充报修超时未处理",
                    content, "SUPPLEMENT", row.getId());
            notifyService.sendToEquipManagers(MSG_TYPE, "补充报修超时未处理",
                    content, "SUPPLEMENT", row.getId());
            supplementMapper.update(null, Wrappers.<RpSupplement>lambdaUpdate()
                    .eq(RpSupplement::getId, row.getId())
                    .set(RpSupplement::getNotifiedProxyAt, LocalDateTime.now()));
        }
        log.info("[supplement] 超时提醒已发送 {} 条", overdue.size());
        return overdue.size();
    }
}
