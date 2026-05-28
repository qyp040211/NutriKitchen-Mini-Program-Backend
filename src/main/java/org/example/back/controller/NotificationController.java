package org.example.back.controller;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import org.example.back.common.Result;
import org.example.back.service.NotificationService;
import org.example.back.util.AuthContext;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@Validated
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    public Result<NotificationService.NotificationListResult> list(
            HttpServletRequest request,
            @RequestParam(required = false) String scene,
            @RequestParam(required = false) Integer isRead,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size
    ) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(notificationService.list(userId, scene, isRead, page, size));
    }

    @GetMapping("/unread-count")
    public Result<NotificationService.UnreadCountResult> unreadCount(HttpServletRequest request) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(notificationService.unreadCount(userId));
    }

    @PostMapping("/{id}/read")
    public Result<AffectedRowsDto> readOne(HttpServletRequest request, @PathVariable Long id) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(new AffectedRowsDto(notificationService.markRead(userId, id)));
    }

    @PostMapping("/read-all")
    public Result<AffectedRowsDto> readAll(HttpServletRequest request, @Valid @RequestBody(required = false) ReadAllReq req) {
        Long userId = AuthContext.requireUserId(request);
        String scene = req == null ? null : req.getScene();
        return Result.ok(new AffectedRowsDto(notificationService.markAllRead(userId, scene)));
    }

    @PostMapping("/read-all/likes")
    public Result<AffectedRowsDto> readAllLikes(HttpServletRequest request) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(new AffectedRowsDto(notificationService.markAllRead(userId, "like")));
    }

    @PostMapping("/read-all/replies")
    public Result<AffectedRowsDto> readAllReplies(HttpServletRequest request) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(new AffectedRowsDto(notificationService.markAllRead(userId, "reply")));
    }

    @PostMapping("/read-all/follows")
    public Result<AffectedRowsDto> readAllFollows(HttpServletRequest request) {
        Long userId = AuthContext.requireUserId(request);
        return Result.ok(new AffectedRowsDto(notificationService.markAllRead(userId, "follow")));
    }

    public record AffectedRowsDto(int affectedRows) {
    }

    @Getter
    @Setter
    public static class ReadAllReq {
        private String scene;
    }
}
