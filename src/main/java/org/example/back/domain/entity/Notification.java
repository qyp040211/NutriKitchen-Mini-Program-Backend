package org.example.back.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "t_notification",
        uniqueConstraints = {
                @UniqueConstraint(name = "uk_notif_biz_key", columnNames = {"biz_key"})
        },
        indexes = {
                @Index(name = "idx_notif_receiver_time_id", columnList = "receiver_id,created_at,id"),
                @Index(name = "idx_notif_receiver_read_time_id", columnList = "receiver_id,is_read,created_at,id")
        })
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "receiver_id", nullable = false)
    private Long receiverId;

    @Column(name = "sender_id", nullable = false)
    private Long senderId;

    @Column(nullable = false, length = 32)
    private String type;

    @Column(name = "target_type", nullable = false, length = 32)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "sub_target_id")
    private Long subTargetId;

    @Column(name = "biz_key", nullable = false, length = 128)
    private String bizKey;

    @Column(length = 255)
    private String content;

    @Column(name = "is_read", nullable = false, columnDefinition = "tinyint unsigned default 0")
    private Integer isRead = 0;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "read_at")
    private LocalDateTime readAt;
}
