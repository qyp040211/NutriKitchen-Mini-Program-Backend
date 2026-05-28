package org.example.back.service.impl;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.back.common.ResultCode;
import org.example.back.common.exception.BizException;
import org.example.back.domain.entity.Notification;
import org.example.back.domain.entity.User;
import org.example.back.event.NotificationEvent;
import org.example.back.repository.NotificationRepository;
import org.example.back.repository.UserRepository;
import org.example.back.service.NotificationService;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@Slf4j
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private static final String SCENE_ALL = "all";
    private static final String SCENE_LIKE = "like";
    private static final String SCENE_REPLY = "reply";
    private static final String SCENE_FOLLOW = "follow";
    private static final String NICKNAME_UNKNOWN = "未知用户";
    private static final int CONTENT_MAX_CODE_POINTS = 50;

    private static final List<String> LIKE_TYPES = List.of("LIKE_BLOG", "LIKE_COMMENT");
    private static final List<String> REPLY_TYPES = List.of("COMMENT_BLOG", "REPLY_COMMENT", "MENTION");
    private static final List<String> FOLLOW_TYPES = List.of("FOLLOW");
    private static final List<String> ALL_TYPES = List.of("LIKE_BLOG", "LIKE_COMMENT", "COMMENT_BLOG", "REPLY_COMMENT", "MENTION", "FOLLOW");

    private final NotificationRepository notificationRepository;
    private final UserRepository userRepository;

    @Override
    @Transactional(readOnly = true)
    public NotificationListResult list(Long receiverId, String scene, Integer isRead, int page, int size) {
        validatePage(page, size);
        validateIsRead(isRead);
        List<String> types = resolveTypes(scene);
        PageRequest pageable = PageRequest.of(page, size);
        Page<Notification> pageData;
        if (isRead == null) {
            pageData = notificationRepository.findByReceiverIdAndTypeInOrderByCreatedAtDescIdDesc(receiverId, types, pageable);
        } else {
            pageData = notificationRepository.findByReceiverIdAndTypeInAndIsReadOrderByCreatedAtDescIdDesc(receiverId, types, isRead, pageable);
        }

        List<Notification> notifications = pageData.getContent();
        Map<Long, User> senderMap = loadSenderMap(notifications);
        List<NotificationItem> items = notifications.stream()
                .map(n -> toItem(n, senderMap.get(n.getSenderId())))
                .toList();

        return new NotificationListResult(
                items,
                page,
                size,
                pageData.getTotalElements(),
                (long) (page + 1) * size < pageData.getTotalElements()
        );
    }

    @Override
    @Transactional(readOnly = true)
    public UnreadCountResult unreadCount(Long receiverId) {
        NotificationRepository.UnreadCountProjection projection = notificationRepository.countUnreadByReceiverId(receiverId);
        if (projection == null) {
            return new UnreadCountResult(0, 0, 0, 0);
        }
        return new UnreadCountResult(
                nullToZero(projection.getTotalUnread()),
                nullToZero(projection.getLikeUnread()),
                nullToZero(projection.getReplyUnread()),
                nullToZero(projection.getFollowUnread())
        );
    }

    @Override
    @Transactional
    public int markRead(Long receiverId, Long notificationId) {
        return notificationRepository.markReadById(notificationId, receiverId, LocalDateTime.now());
    }

    @Override
    @Transactional
    public int markAllRead(Long receiverId, String scene) {
        List<String> types = resolveTypes(scene);
        if (types.size() == ALL_TYPES.size()) {
            return notificationRepository.markAllRead(receiverId, LocalDateTime.now());
        }
        return notificationRepository.markAllReadByTypes(receiverId, types, LocalDateTime.now());
    }

    @Override
    @Transactional
    public void createByEvent(NotificationEvent event) {
        if (event == null || event.senderId() == null || event.receiverId() == null) {
            log.warn("notification event ignored: empty sender/receiver");
            return;
        }
        if (event.senderId().equals(event.receiverId())) {
            log.info("notification event ignored: sender equals receiver, bizKey={}", event.bizKey());
            return;
        }
        if (event.bizKey() == null || event.bizKey().isBlank()) {
            log.warn("notification event ignored: empty bizKey");
            return;
        }
        if (notificationRepository.existsByBizKey(event.bizKey())) {
            log.info("notification event ignored: duplicated bizKey={}", event.bizKey());
            return;
        }
        Notification n = new Notification();
        n.setReceiverId(event.receiverId());
        n.setSenderId(event.senderId());
        n.setType(event.type().name());
        n.setTargetType(event.targetType().name());
        n.setTargetId(event.targetId() == null ? 0L : event.targetId());
        n.setSubTargetId(event.subTargetId());
        n.setBizKey(event.bizKey());
        n.setContent(safeSubstr(event.content(), CONTENT_MAX_CODE_POINTS));
        n.setIsRead(0);
        try {
            notificationRepository.save(n);
            log.info("notification inserted: type={}, receiverId={}, bizKey={}", n.getType(), n.getReceiverId(), n.getBizKey());
        } catch (DataIntegrityViolationException ex) {
            if (notificationRepository.existsByBizKey(event.bizKey())) {
                log.info("notification deduplicated by unique key: bizKey={}", event.bizKey());
                return;
            }
            log.error("notification insert failed: bizKey={}, type={}, receiverId={}", event.bizKey(), event.type(), event.receiverId(), ex);
            throw ex;
        }
    }

    private Map<Long, User> loadSenderMap(List<Notification> notifications) {
        if (notifications.isEmpty()) {
            return Collections.emptyMap();
        }
        Set<Long> senderIds = notifications.stream()
                .map(Notification::getSenderId)
                .filter(id -> id != null && id > 0)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        if (senderIds.isEmpty()) {
            return Collections.emptyMap();
        }
        return userRepository.findAllById(senderIds)
                .stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
    }

    private NotificationItem toItem(Notification n, User sender) {
        SenderInfo senderInfo = new SenderInfo(
                n.getSenderId(),
                sender == null || sender.getNickname() == null || sender.getNickname().isBlank() ? NICKNAME_UNKNOWN : sender.getNickname(),
                sender == null ? "" : sender.getAvatarUrl()
        );
        return new NotificationItem(
                n.getId(),
                senderInfo,
                n.getType(),
                n.getTargetType(),
                n.getTargetId(),
                n.getSubTargetId(),
                n.getContent(),
                n.getIsRead(),
                n.getCreatedAt()
        );
    }

    private List<String> resolveTypes(String scene) {
        String normalized = scene == null || scene.isBlank() ? SCENE_ALL : scene.trim().toLowerCase();
        return switch (normalized) {
            case SCENE_ALL -> ALL_TYPES;
            case SCENE_LIKE -> LIKE_TYPES;
            case SCENE_REPLY -> REPLY_TYPES;
            case SCENE_FOLLOW -> FOLLOW_TYPES;
            default -> throw new BizException(ResultCode.PARAM_ERROR, "scene 参数不合法");
        };
    }

    private void validateIsRead(Integer isRead) {
        if (isRead == null) {
            return;
        }
        if (isRead != 0 && isRead != 1) {
            throw new BizException(ResultCode.PARAM_ERROR, "isRead 参数不合法");
        }
    }

    private void validatePage(int page, int size) {
        if (page < 0 || size <= 0) {
            throw new BizException(ResultCode.PARAM_ERROR, "分页参数不合法");
        }
    }

    private String safeSubstr(String s, int maxCodePoints) {
        if (s == null || s.isEmpty()) {
            return "";
        }
        int total = s.codePointCount(0, s.length());
        if (total <= maxCodePoints) {
            return s;
        }
        int end = s.offsetByCodePoints(0, maxCodePoints);
        return s.substring(0, end) + "...";
    }

    private long nullToZero(Long value) {
        return value == null ? 0L : value;
    }
}
