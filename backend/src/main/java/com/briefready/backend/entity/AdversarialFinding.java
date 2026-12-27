package com.briefready.backend.entity;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.enums.AdversarialReviewStatus;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "adversarial_findings", uniqueConstraints = @UniqueConstraint(
        name = "uk_adversarial_findings_run_temp_id", columnNames = {"run_id", "ai_temp_id"}
), indexes = @Index(name = "idx_adversarial_findings_run", columnList = "run_id"))
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AdversarialFinding {
    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "run_id", nullable = false)
    private AdversarialRun run;

    @Column(name = "ai_temp_id", nullable = false, length = 40)
    private String aiTempId;

    @Column(nullable = false, length = 24)
    private String analyst;

    @Column(nullable = false, length = 200)
    private String title;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String failureScenario;

    @Column(nullable = false, length = 16)
    private String severity;

    @Column(nullable = false, length = 16)
    private String likelihood;

    @Column(nullable = false)
    private Double confidence;

    @Column(nullable = false, length = 16)
    private String priority;

    @Column(nullable = false, length = 24)
    private String riskBasis;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String affectedRequirementIds;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String evidence;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String assumptions;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String openQuestions;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String suggestedMitigation;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String originalOutput;

    @Column(nullable=false, columnDefinition="TEXT")
    @Builder.Default
    private String analysts = "[]";

    @Column(columnDefinition="TEXT")
    private String resolution;

    @Column(name="merged_into_finding_id")
    private UUID mergedIntoFindingId;

    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="resolution_brief_version_id")
    private BriefVersion resolutionBriefVersion;

    @ManyToOne(fetch=FetchType.LAZY)
    @JoinColumn(name="resolution_actor_user_id")
    private UserAccount resolutionActor;

    private LocalDateTime resolutionAt;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 16)
    private AdversarialReviewStatus reviewStatus;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        if (createdAt == null) createdAt = UtcDateTime.now();
        if (reviewStatus == null) reviewStatus = AdversarialReviewStatus.PENDING;
    }
}
