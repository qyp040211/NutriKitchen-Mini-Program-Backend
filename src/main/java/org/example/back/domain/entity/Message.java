package org.example.back.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "t_message", uniqueConstraints = {
        @UniqueConstraint(name = "uk_sender_client_msg", columnNames = {"sender_id", "client_msg_id"})
})
public class Message {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "conversation_id", nullable = false)
    private Long conversationId;

    @Column(name = "client_msg_id", nullable = false, length = 64)
    private String clientMsgId;

    @Column(name = "sender_id", nullable = false)
    private Long senderId;

    @Column(name = "receiver_id", nullable = false)
    private Long receiverId;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @Column(nullable = false, columnDefinition = "tinyint unsigned default 1")
    private Integer type = 1;

    @Column(nullable = false, columnDefinition = "tinyint unsigned default 1")
    private Integer status = 1;

    @Column(name = "read_status", nullable = false, columnDefinition = "tinyint unsigned default 0")
    private Integer readStatus = 0;

    @Column(name = "deleted_by_sender", nullable = false, columnDefinition = "tinyint(1) default 0")
    private Integer deletedBySender = 0;

    @Column(name = "deleted_by_receiver", nullable = false, columnDefinition = "tinyint(1) default 0")
    private Integer deletedByReceiver = 0;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;
}

