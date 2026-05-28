package org.example.back.repository;

import org.example.back.domain.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.Collection;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    boolean existsByBizKey(String bizKey);

    Page<Notification> findByReceiverIdAndTypeInOrderByCreatedAtDescIdDesc(Long receiverId, Collection<String> types, Pageable pageable);

    Page<Notification> findByReceiverIdAndTypeInAndIsReadOrderByCreatedAtDescIdDesc(Long receiverId, Collection<String> types, Integer isRead, Pageable pageable);

    @Query(value = """
            select
                count(*) as totalUnread,
                coalesce(sum(case when n.type in ('LIKE_BLOG','LIKE_COMMENT') then 1 else 0 end), 0) as likeUnread,
                coalesce(sum(case when n.type in ('COMMENT_BLOG','REPLY_COMMENT','MENTION') then 1 else 0 end), 0) as replyUnread,
                coalesce(sum(case when n.type = 'FOLLOW' then 1 else 0 end), 0) as followUnread
            from t_notification n
            where n.receiver_id = :receiverId and n.is_read = 0
            """, nativeQuery = true)
    UnreadCountProjection countUnreadByReceiverId(@Param("receiverId") Long receiverId);

    @Modifying
    @Query("""
            update Notification n
            set n.isRead = 1, n.readAt = :readAt
            where n.id = :id and n.receiverId = :receiverId and n.isRead = 0
            """)
    int markReadById(@Param("id") Long id, @Param("receiverId") Long receiverId, @Param("readAt") LocalDateTime readAt);

    @Modifying
    @Query("""
            update Notification n
            set n.isRead = 1, n.readAt = :readAt
            where n.receiverId = :receiverId and n.isRead = 0
            """)
    int markAllRead(@Param("receiverId") Long receiverId, @Param("readAt") LocalDateTime readAt);

    @Modifying
    @Query("""
            update Notification n
            set n.isRead = 1, n.readAt = :readAt
            where n.receiverId = :receiverId and n.isRead = 0 and n.type in :types
            """)
    int markAllReadByTypes(@Param("receiverId") Long receiverId,
                           @Param("types") Collection<String> types,
                           @Param("readAt") LocalDateTime readAt);

    interface UnreadCountProjection {
        Long getTotalUnread();

        Long getLikeUnread();

        Long getReplyUnread();

        Long getFollowUnread();
    }
}
