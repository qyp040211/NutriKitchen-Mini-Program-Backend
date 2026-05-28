package org.example.back.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "t_conversation", uniqueConstraints = {
        @UniqueConstraint(name = "uk_conversation_users", columnNames = {"user1_id", "user2_id"})
})
public class Conversation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user1_id", nullable = false)
    private Long user1Id;

    @Column(name = "user2_id", nullable = false)
    private Long user2Id;

    @Column(name = "last_message_id")
    private Long lastMessageId;

    @Column(name = "last_message_content", length = 255)
    private String lastMessageContent;

    @Column(name = "user1_unread", nullable = false, columnDefinition = "int unsigned default 0")
    private Integer user1Unread = 0;

    @Column(name = "user2_unread", nullable = false, columnDefinition = "int unsigned default 0")
    private Integer user2Unread = 0;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}

