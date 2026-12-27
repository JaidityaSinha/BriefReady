package com.briefready.backend.entity;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.enums.ProjectRole;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "project_audit_events",
        indexes = @Index(
                name = "idx_project_audit_events_project_created",
                columnList = "project_id, created_at"
        )
)
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectAuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_user_id")
    private UserAccount actor;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "subject_user_id")
    private UserAccount subject;

    @Column(nullable = false, length = 48)
    private String eventType;

    @Enumerated(EnumType.STRING)
    @Column(length = 24)
    private ProjectRole previousRole;

    @Enumerated(EnumType.STRING)
    @Column(length = 24)
    private ProjectRole nextRole;

    @Column(length = 500)
    private String details;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = UtcDateTime.now();
    }
}
