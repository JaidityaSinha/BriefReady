package com.briefready.backend.entity;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.enums.ScopeChangeReviewStatus;
import com.briefready.backend.enums.ScopeChangeType;
import com.briefready.backend.enums.ScopeImpact;
import com.briefready.backend.enums.ScopeRemovalReviewStatus;
import com.briefready.backend.enums.ApprovalStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "scope_changes")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScopeChange {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "resulting_requirement_id")
    private Requirement resultingRequirement;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ScopeChangeType changeType;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private ScopeChangeType aiSuggestedType;

    @Column
    private Double aiConfidence;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String description;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String affectedRequirementIds;

    @Column(columnDefinition = "TEXT")
    private String aiAffectedRequirementIds;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ScopeImpact impact;

    @Column(columnDefinition = "TEXT")
    private String originalText;

    @Column(columnDefinition = "TEXT")
    private String proposedText;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String newClientRequest;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ScopeChangeReviewStatus reviewStatus;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ScopeRemovalReviewStatus removalReviewStatus;

    @Enumerated(EnumType.STRING)
    @Column(length = 20)
    private ApprovalStatus requirementReviewStatus;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    private LocalDateTime reviewedAt;

    private LocalDateTime removalReviewedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "classification_resolved_by_user_id")
    private UserAccount classificationResolvedBy;

    private LocalDateTime classificationResolvedAt;

    @PrePersist
    protected void onCreate() {
        createdAt = UtcDateTime.now();
        if (reviewStatus == null) {
            reviewStatus = ScopeChangeReviewStatus.PENDING;
        }
    }
}
