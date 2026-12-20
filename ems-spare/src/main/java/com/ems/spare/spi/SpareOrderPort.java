package com.ems.spare.spi;

import java.util.Collection;
import java.util.Map;

/**
 * 备件域访问工单域的端口。ems-spare 不能反向依赖 ems-repair（ems-repair 已依赖 ems-spare），
 * 因此由 ems-repair 提供实现，接口放本模块（《01》模块依赖约束）。
 */
public interface SpareOrderPort {

    /**
     * 领用前置校验：工单存在、状态为 IN_PROGRESS / WAITING_CONFIRM、且派遣对象是当前用户。
     *
     * @throws com.ems.common.exception.BizException 404 / 400 / 403
     */
    void assertUsableForUsage(Long workOrderId, Long userId);

    /** 批量取工单号，用于领用记录列表展示。 */
    Map<Long, String> orderNos(Collection<Long> workOrderIds);
}
