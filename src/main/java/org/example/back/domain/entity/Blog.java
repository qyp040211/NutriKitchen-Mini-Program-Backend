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
@Table(name = "t_blog")
public class Blog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "author_id", nullable = false)
    private Long authorId;

    @Column(nullable = false, length = 128)
    private String title;

    @Column(nullable = false, columnDefinition = "text")
    private String content;

    @Column(name = "media_json", columnDefinition = "json")
    private String mediaJson;

    @Column(name = "recipe_id", nullable = false)
    private Long recipeId;

    @Column(name = "category_id", nullable = false, columnDefinition = "tinyint unsigned")
    private Integer categoryId;

    @Column(nullable = false, columnDefinition = "tinyint unsigned default 0")
    private Integer status = 0;

    @Column(name = "status_reason", length = 255)
    private String statusReason;

    @Column(name = "like_count", nullable = false, columnDefinition = "int unsigned default 0")
    private Integer likeCount = 0;

    @Column(name = "comment_count", nullable = false, columnDefinition = "int unsigned default 0")
    private Integer commentCount = 0;

    @Column(name = "favorite_count", nullable = false, columnDefinition = "int unsigned default 0")
    private Integer favoriteCount = 0;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
