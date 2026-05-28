package org.example.back.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.time.LocalDateTime;

@Getter
@Setter
@Entity
@Table(name = "t_report")
public class Report {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reporter_id", nullable = false)
    private Long reporterId;

    @Column(name = "target_type", nullable = false, length = 16)
    private String targetType;

    @Column(name = "target_id", nullable = false)
    private Long targetId;

    @Column(name = "reason_type", nullable = false, length = 32)
    private String reasonType;

    @Column(length = 255)
    private String description;

    @Column(name = "evidence_json", columnDefinition = "json")
    private String evidenceJson;

    @Column(nullable = false, columnDefinition = "tinyint unsigned default 0")
    private Integer status = 0;

    @Column(name = "handled_by")
    private Long handledBy;

    @Column(name = "handle_note", length = 255)
    private String handleNote;

    @CreationTimestamp
    @Column(name = "created_at", updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "handled_at")
    private LocalDateTime handledAt;
}
