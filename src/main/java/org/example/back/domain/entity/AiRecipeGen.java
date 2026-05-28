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
@Table(name = "t_ai_recipe_generation")
public class AiRecipeGen {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "user_id", nullable = false)
    private Long userId;

    @Column(length = 50, nullable = false, columnDefinition = "varchar(50) default 'deepseek-v3'")
    private String model = "deepseek-v3";

    @Column(name = "request_json", nullable = false, columnDefinition = "text")
    private String requestJson;

    @Column(name = "prompt", columnDefinition = "text")
    private String prompt;

    @Column(name = "suggestion", length = 500)
    private String suggestion;

    @Column(name = "draft_json", columnDefinition = "text")
    private String draftJson;

    @Column(name = "status", nullable = false, columnDefinition = "tinyint unsigned default 0")
    private Integer status = 0;

    @Column(name = "error_message", length = 500)
    private String errorMessage;

    @Column(name = "version", nullable = false, columnDefinition = "int unsigned default 1")
    private Integer version = 1;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
