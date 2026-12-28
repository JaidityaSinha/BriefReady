package com.briefready.backend.entity;

import com.briefready.backend.util.UtcDateTime;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "brief_versions",
        uniqueConstraints = {
                @UniqueConstraint(
                        name = "uk_brief_versions_project_version",
                        columnNames = {"project_id", "version_number"}
                )
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BriefVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @Column(nullable = false)
    private Integer versionNumber;

    @Column(nullable = false)
    private Integer majorVersion;

    @Column(nullable = false)
    private Integer minorVersion;

    @Builder.Default
    @Column(nullable = false)
    private Integer patchVersion = 0;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String snapshot;

    @Column(length = 500)
    private String changeSummary;

    @Column(nullable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = UtcDateTime.now();
    }
}
