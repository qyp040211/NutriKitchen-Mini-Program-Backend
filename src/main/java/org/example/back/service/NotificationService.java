package org.example.back.service;

import org.example.back.event.NotificationEvent;

import java.time.LocalDateTime;
import java.util.List;

public interface NotificationService {

    NotificationListResult list(Long receiverId, String scene, Integer isRead, int page, int size);

    UnreadCountResult unreadCount(Long receiverId);

    int markRead(Long receiverId, Long notificationId);

    int markAllRead(Long receiverId, String scene);

    void createByEvent(NotificationEvent event);

    record SenderInfo(Long id, String nickname, String avatarUrl) {
    }

    record NotificationItem(
            Long id,
            SenderInfo sender,
            String type,
            String targetType,
            Long targetId,
            Long subTargetId,
            String content,
            Integer isRead,
            LocalDateTime createdAt
    ) {
    }

    record NotificationListResult(
            List<NotificationItem> items,
            int page,
            int size,
            long total,
            boolean hasMore
    ) {
    }

    record UnreadCountResult(
            long totalUnread,
            long likeUnread,
            long replyUnread,
            long followUnread
    ) {
    }
}
