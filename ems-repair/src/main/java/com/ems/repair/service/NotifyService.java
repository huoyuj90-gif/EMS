package com.ems.repair.service;

import com.ems.common.api.PageQuery;
import com.ems.common.api.PageResult;
import com.ems.repair.vo.NotificationVO;

import java.util.List;

/**
 * 站内信（《开发文档》6.10）。写通知统一在业务事务提交后落库（afterCommit），
 * 既保证业务回滚时不产生「幽灵通知」，也避免通知写失败反过来拖垮业务事务。
 */
public interface NotifyService {

    void send(List<Long> receiverIds, String msgType, String title, String content, String refType, Long refId);

    /** 发给全体启用状态的设备管理员。 */
    void sendToEquipManagers(String msgType, String title, String content, String refType, Long refId);

    /** 发给指定车间启用状态的主管（is_supervisor=1 的 OPERATOR）。 */
    void sendToDeptSupervisors(Long deptId, String msgType, String title, String content, String refType, Long refId);

    PageResult<NotificationVO> page(Boolean unreadOnly, PageQuery query);

    long unreadCount();

    void markRead(Long id);

    void markAllRead();
}
