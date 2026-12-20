package com.ems.repair.service.impl;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.ems.common.api.ErrorCode;
import com.ems.common.api.PageQuery;
import com.ems.common.api.PageResult;
import com.ems.common.context.UserContext;
import com.ems.common.exception.BizException;
import com.ems.common.security.Role;
import com.ems.repair.entity.NtMessage;
import com.ems.repair.mapper.NtMessageMapper;
import com.ems.repair.service.NotifyService;
import com.ems.repair.vo.NotificationVO;
import com.ems.system.entity.SysUser;
import com.ems.system.mapper.SysUserMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 站内信实现，接收人仍按「启用 + 角色」实时查库，避免给已停用账号发信。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class NotifyServiceImpl implements NotifyService {

    private final NtMessageMapper messageMapper;
    private final SysUserMapper userMapper;

    @Override
    @Transactional
    public void send(List<Long> receiverIds, String msgType, String title, String content, String refType, Long refId) {
        if (receiverIds == null || receiverIds.isEmpty()) {
            return;
        }
        for (Long receiverId : receiverIds.stream().distinct().toList()) {
            NtMessage message = new NtMessage();
            message.setReceiverId(receiverId);
            message.setMsgType(msgType);
            message.setTitle(title);
            message.setContent(content);
            message.setRefType(refType);
            message.setRefId(refId);
            message.setIsRead(0);
            messageMapper.insert(message);
        }
        log.info("[notify] {} -> {} 人：{}", msgType, receiverIds.size(), title);
    }

    @Override
    @Transactional
    public void sendToEquipManagers(String msgType, String title, String content, String refType, Long refId) {
        List<Long> ids = userMapper.selectList(Wrappers.<SysUser>lambdaQuery()
                        .eq(SysUser::getRole, Role.EQUIP_MANAGER.name())
                        .eq(SysUser::getStatus, 1))
                .stream()
                .map(SysUser::getId)
                .toList();
        send(ids, msgType, title, content, refType, refId);
    }

    @Override
    public PageResult<NotificationVO> page(Boolean unreadOnly, PageQuery query) {
        Long userId = UserContext.userId();
        Page<NtMessage> page = messageMapper.selectPage(
                new Page<>(query.normalizedPageNum(), query.normalizedPageSize()),
                Wrappers.<NtMessage>lambdaQuery()
                        .eq(NtMessage::getReceiverId, userId)
                        .eq(Boolean.TRUE.equals(unreadOnly), NtMessage::getIsRead, 0)
                        .orderByDesc(NtMessage::getId));
        List<NotificationVO> rows = page.getRecords().stream()
                .map(message -> NotificationVO.builder()
                        .id(message.getId())
                        .msgType(message.getMsgType())
                        .title(message.getTitle())
                        .content(message.getContent())
                        .refType(message.getRefType())
                        .refId(message.getRefId())
                        .isRead(Integer.valueOf(1).equals(message.getIsRead()))
                        .createdAt(message.getCreatedAt())
                        .build())
                .toList();
        return PageResult.of(rows, page.getTotal(), page.getCurrent(), page.getSize());
    }

    @Override
    public long unreadCount() {
        return messageMapper.selectCount(Wrappers.<NtMessage>lambdaQuery()
                .eq(NtMessage::getReceiverId, UserContext.userId())
                .eq(NtMessage::getIsRead, 0));
    }

    @Override
    @Transactional
    public void markRead(Long id) {
        NtMessage message = messageMapper.selectById(id);
        if (message == null) {
            throw new BizException(ErrorCode.NOT_FOUND, "通知不存在");
        }
        if (!message.getReceiverId().equals(UserContext.userId())) {
            throw new BizException(ErrorCode.FORBIDDEN, "无权操作他人通知");
        }
        if (Integer.valueOf(1).equals(message.getIsRead())) {
            return;
        }
        messageMapper.update(null, Wrappers.<NtMessage>lambdaUpdate()
                .eq(NtMessage::getId, id)
                .set(NtMessage::getIsRead, 1)
                .set(NtMessage::getReadAt, LocalDateTime.now()));
    }

    @Override
    @Transactional
    public void markAllRead() {
        messageMapper.update(null, Wrappers.<NtMessage>lambdaUpdate()
                .eq(NtMessage::getReceiverId, UserContext.userId())
                .eq(NtMessage::getIsRead, 0)
                .set(NtMessage::getIsRead, 1)
                .set(NtMessage::getReadAt, LocalDateTime.now()));
    }
}
