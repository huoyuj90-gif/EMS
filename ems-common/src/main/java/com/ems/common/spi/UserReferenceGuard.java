package com.ems.common.spi;

/**
 * 用户删除前的引用校验扩展点。
 * <p>
 * 由依赖方向下游的模块实现（如 ems-repair 校验「名下有未完成工单」），
 * ems-system 只依赖本接口，避免 system → repair 的反向依赖（《01》2.2）。
 * 实现须在存在引用时抛 {@link com.ems.common.exception.BizException}（400）。
 */
public interface UserReferenceGuard {

    void ensureDeletable(Long userId);
}
