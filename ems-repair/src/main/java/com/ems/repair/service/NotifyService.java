package com.ems.repair.service;

import com.ems.common.api.PageQuery;
import com.ems.common.api.PageResult;
import com.ems.repair.vo.NotificationVO;

import java.util.List;

/**
 * 站内信（《开发文档》6.10）。通知随主业务事务写入，主事务回滚则通知不落库（等价于 afterCommit 的「无幽灵通知」目标）。
 */
public interface NotifyService {

    void send(List<Long> receiverIds, String msgType, String title, String content, String refType, Long refId);

    /** 发给全体启用状态的设备管理员。 */
    void sendToEquipManagers(String msgType, String title, String content, String refType, Long refId);

    PageResult<NotificationVO> page(Boolean unreadOnly, PageQuery query);

    long unreadCount();

    void markRead(Long id);

    void markAllRead();
}
