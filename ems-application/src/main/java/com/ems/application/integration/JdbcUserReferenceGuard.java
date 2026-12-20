package com.ems.application.integration;

import com.ems.common.api.ErrorCode;
import com.ems.common.exception.BizException;
import com.ems.common.spi.UserReferenceGuard;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * 用户删除保护：名下有未完成工单（作为技术员或报修人）时拒绝（《03》3.1）。
 * 与工单表打交道的部分放在 ems-application，system 只依赖 SPI。
 */
@Component
@RequiredArgsConstructor
public class JdbcUserReferenceGuard implements UserReferenceGuard {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void ensureDeletable(Long userId) {
        Integer count = jdbcTemplate.queryForObject("""
                SELECT COUNT(*) FROM rp_work_order w
                LEFT JOIN rp_request r ON r.id = w.request_id
                WHERE (w.assignee_id = ? OR r.reporter_id = ?)
                  AND w.status IN ('PENDING','ASSIGNED','IN_PROGRESS','WAITING_CONFIRM')
                """, Integer.class, userId, userId);
        if (count != null && count > 0) {
            throw new BizException(ErrorCode.BAD_REQUEST, "该用户名下还有 " + count + " 张未完成工单，不能删除");
        }
    }
}
