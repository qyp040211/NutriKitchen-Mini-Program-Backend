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
@Table(name = "t_comment")
public class Comment {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "blog_id", nullable = false)
    private Long blogId;

    @Column(name = "author_id", nullable = false)
    private Long authorId;

    @Column(name = "root_comment_id")
    private Long rootCommentId;

    @Column(name = "parent_comment_id")
    private Long parentCommentId;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @Column(name = "mention_user_ids_json", columnDefinition = "json")
    private String mentionUserIdsJson;

    @Column(name = "like_count", nullable = false, columnDefinition = "int unsigned default 0")
    private Integer likeCount = 0;

    @Column(nullable = false, columnDefinition = "tinyint unsigned default 1")
    private Integer status = 1;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
