package org.example.back.event;

import org.example.back.domain.enums.NotificationTargetType;
import org.example.back.domain.enums.NotificationType;

public record NotificationEvent(
        Long senderId,
        Long receiverId,
        NotificationType type,
        NotificationTargetType targetType,
        Long targetId,
        Long subTargetId,
        String content,
        String bizKey
) {
}
