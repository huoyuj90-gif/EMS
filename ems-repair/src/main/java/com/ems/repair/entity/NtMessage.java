package com.ems.repair.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内信（nt_message）。M2 先落库（自动派工/待调度/转派/取消），列表与已读在 M3 完整界面接入。
 */
@Data
@TableName("nt_message")
public class NtMessage {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long receiverId;

    /** 见《开发文档》6.10 通知规则 */
    private String msgType;

    private String title;

    private String content;

    /** WORK_ORDER / SUPPLEMENT / PM_PLAN */
    private String refType;

    private Long refId;

    private Integer isRead;

    private LocalDateTime readAt;

    private LocalDateTime createdAt;
}
