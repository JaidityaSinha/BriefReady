package com.briefready.backend.entity;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.enums.AdversarialRunStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "adversarial_runs", indexes = {
        @Index(name = "idx_adversarial_runs_project_created", columnList = "project_id, created_at")
})
@Getter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdversarialRun {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Setter
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "created_by_user_id", nullable = false)
    private UserAccount createdBy;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "brief_version_id")
    private BriefVersion briefVersion;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    @Setter
    private AdversarialRunStatus status;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String contextSnapshot;

    @Column(nullable = false, length = 64)
    private String contentHash;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @Setter
    private LocalDateTime startedAt;
    @Setter
    private LocalDateTime completedAt;

    @Column(length = 500)
    @Setter
    private String failureMessage;

    @Column(nullable=false)
    @Builder.Default
    @Setter
    private boolean stale = false;

    @Column(length=500)
    @Setter
    private String staleReason;

    @Setter
    private LocalDateTime staleAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = UtcDateTime.now();
        if (status == null) status = AdversarialRunStatus.PENDING;
    }
}
