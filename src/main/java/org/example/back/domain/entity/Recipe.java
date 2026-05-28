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
@Table(name = "t_recipe")
public class Recipe {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "author_id", nullable = false)
    private Long authorId;

    @Column(nullable = false, length = 128)
    private String name;

    @Column(length = 255)
    private String summary;

    @Column(name = "cover_url", length = 255)
    private String coverUrl;

    @Column(name = "cook_time")
    private Integer cookTime;

    @Column(name = "category_id", nullable = false, columnDefinition = "tinyint unsigned default 1")
    private Integer categoryId = 1;

    @Column(name = "calories")
    private Integer calories;

    @Column(name = "nutrition_json", columnDefinition = "json")
    private String nutritionJson;

    @Column(name = "ingredients_json", nullable = false, columnDefinition = "json")
    private String ingredientsJson;

    @Column(name = "steps_json", nullable = false, columnDefinition = "json")
    private String stepsJson;

    @Column(name = "tags_json", columnDefinition = "json")
    private String tagsJson;

    @Column(nullable = false, columnDefinition = "tinyint unsigned default 0")
    private Integer status = 0;

    @Column(name = "status_reason", length = 255)
    private String statusReason;

    @Column(name = "favorite_count", nullable = false, columnDefinition = "int unsigned default 0")
    private Integer favoriteCount = 0;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
