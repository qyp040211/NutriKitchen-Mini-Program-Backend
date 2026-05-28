package org.example.back.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UpdateTimestamp;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "t_ingredient")
public class Ingredient {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 16)
    private String code;

    @Column(nullable = false, length = 32)
    private String name;

    @Column(name = "category_id", nullable = false, columnDefinition = "tinyint unsigned")
    private Integer categoryId;

    @Column(nullable = false, columnDefinition = "tinyint unsigned default 1")
    private Integer status = 1;

    @Column(nullable = false, columnDefinition = "tinyint unsigned default 1")
    private Integer source = 1;

    @Column(name = "hit_count", nullable = false, columnDefinition = "int unsigned default 0")
    private Integer hitCount = 0;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @UpdateTimestamp
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;
}
