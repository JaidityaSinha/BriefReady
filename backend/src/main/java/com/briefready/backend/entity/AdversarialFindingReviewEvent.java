package com.briefready.backend.entity;

import com.briefready.backend.util.UtcDateTime;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity @Table(name="adversarial_finding_review_events", indexes=@Index(name="idx_finding_review_event_finding", columnList="finding_id, created_at"))
@Getter @NoArgsConstructor @AllArgsConstructor @Builder
public class AdversarialFindingReviewEvent {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="finding_id", nullable=false)
    private AdversarialFinding finding;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="actor_user_id", nullable=false)
    private UserAccount actor;
    @Setter
    @ManyToOne(fetch=FetchType.LAZY) @JoinColumn(name="brief_version_id")
    private BriefVersion briefVersion;
    @Builder.Default
    @Column(name="event_type", length=16)
    private String eventType = "DECISION";
    @Column(nullable=false, length=16) private String status;
    @Column(columnDefinition="TEXT") private String resolution;
    @Column(nullable=false) private LocalDateTime createdAt;
    @PrePersist protected void onCreate() {
        if (createdAt == null) createdAt=UtcDateTime.now();
        if (eventType == null) eventType="DECISION";
    }
}
