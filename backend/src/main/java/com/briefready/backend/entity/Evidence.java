package com.briefready.backend.entity;

import com.briefready.backend.util.UtcDateTime;

import jakarta.persistence.*;
import lombok.*;
import com.briefready.backend.enums.EvidenceLifecycleStatus;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "evidence")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Evidence {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "requirement_id")
    private Requirement requirement;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "scope_change_id")
    private ScopeChange scopeChange;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    @Builder.Default
    private EvidenceLifecycleStatus lifecycleStatus =
            EvidenceLifecycleStatus.ACTIVE;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String sourceText;

    @Column
    private Integer startOffset;

    @Column
    private Integer endOffset;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = UtcDateTime.now();
        if (lifecycleStatus == null) {
            lifecycleStatus = EvidenceLifecycleStatus.ACTIVE;
        }
    }
}
