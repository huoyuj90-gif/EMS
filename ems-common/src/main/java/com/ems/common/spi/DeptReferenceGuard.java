package com.ems.common.spi;

/**
 * 车间删除前的引用校验扩展点，由 ems-equipment 实现（校验车间下是否有设备）。
 * 实现须在存在引用时抛 {@link com.ems.common.exception.BizException}（400）。
 */
public interface DeptReferenceGuard {

    void ensureDeletable(Long deptId);
}
