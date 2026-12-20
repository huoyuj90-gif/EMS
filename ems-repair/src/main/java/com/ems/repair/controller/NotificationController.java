package com.ems.repair.controller;

import com.ems.common.api.PageQuery;
import com.ems.common.api.PageResult;
import com.ems.common.api.Result;
import com.ems.repair.service.NotifyService;
import com.ems.repair.vo.NotificationVO;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

/**
 * 站内信接口（《03》9）：本人通知分页、未读数（顶部角标 60s 轮询）、已读。
 */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotifyService notifyService;

    @GetMapping
    public Result<PageResult<NotificationVO>> page(@RequestParam(required = false) Boolean unreadOnly,
                                                  PageQuery query) {
        return Result.ok(notifyService.page(unreadOnly, query));
    }

    @GetMapping("/unread-count")
    public Result<Map<String, Long>> unreadCount() {
        return Result.ok(Map.of("count", notifyService.unreadCount()));
    }

    @PostMapping("/{id}/read")
    public Result<Void> read(@PathVariable Long id) {
        notifyService.markRead(id);
        return Result.ok();
    }

    @PostMapping("/read-all")
    public Result<Void> readAll() {
        notifyService.markAllRead();
        return Result.ok();
    }
}
