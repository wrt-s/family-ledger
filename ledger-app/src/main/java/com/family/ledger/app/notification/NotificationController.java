package com.family.ledger.app.notification;

import com.family.ledger.api.notification.NotificationVO;
import com.family.ledger.common.Result;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

/** 站内通知 */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public Result<List<NotificationVO>> list() {
        return Result.ok(notificationService.listMine());
    }

    @GetMapping("/unread-count")
    public Result<Map<String, Integer>> unreadCount() {
        return Result.ok(Map.of("count", notificationService.unreadCount()));
    }

    @PostMapping("/read-all")
    public Result<Void> readAll() {
        notificationService.markAllRead();
        return Result.ok();
    }

    @PostMapping("/{id}/read")
    public Result<Void> read(@PathVariable String id) {
        notificationService.markRead(id);
        return Result.ok();
    }
}
