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
@Table(name = "t_blog_category")
public class BlogCategory {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(nullable = false, length = 16)
    private String name;

    @Column(length = 64)
    private String icon;

    @Column(name = "sort_order", nullable = false, columnDefinition = "tinyint unsigned default 0")
    private Integer sortOrder = 0;

    @Column(name = "is_default", nullable = false, columnDefinition = "tinyint unsigned default 0")
    private Integer isDefault = 0;

    @Column(name = "is_show", nullable = false, columnDefinition = "tinyint unsigned default 1")
    private Integer isShow = 1;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
