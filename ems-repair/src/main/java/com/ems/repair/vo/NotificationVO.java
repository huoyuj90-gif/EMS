package com.ems.repair.vo;

import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 站内信条目（《03》9）。
 */
@Data
@Builder
public class NotificationVO {

    private Long id;
    private String msgType;
    private String title;
    private String content;
    private String refType;
    private Long refId;
    private Boolean isRead;
    private LocalDateTime createdAt;
}
