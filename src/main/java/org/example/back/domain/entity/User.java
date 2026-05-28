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
@Table(name = "t_user")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true, length = 64)
    private String openid;

    @Column(length = 64)
    private String nickname;

    @Column(name = "avatar_url", length = 255)
    private String avatarUrl;

    @Column(length = 255)
    private String bio;

    /**
     * 0=USER, 1=ADMIN
     */
    @Column(nullable = false, columnDefinition = "tinyint unsigned default 0")
    private Integer role = 0;

    @Column(name = "follower_count", nullable = false, columnDefinition = "int unsigned default 0")
    private Integer followerCount = 0;

    @Column(name = "following_count", nullable = false, columnDefinition = "int unsigned default 0")
    private Integer followingCount = 0;

    @Column(nullable = false, columnDefinition = "tinyint unsigned default 1")
    private Integer status = 1;

    @Column(name = "ban_reason", length = 255)
    private String banReason;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
