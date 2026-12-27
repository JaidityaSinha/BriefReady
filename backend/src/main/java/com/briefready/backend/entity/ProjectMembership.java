package com.briefready.backend.entity;

import com.briefready.backend.util.UtcDateTime;

import com.briefready.backend.enums.ProjectRole;
import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(
        name = "project_memberships",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_project_memberships_project_user",
                columnNames = {"project_id", "user_id"}
        ),
        indexes = {
                @Index(name = "idx_project_memberships_user_id", columnList = "user_id"),
                @Index(name = "idx_project_memberships_project_id", columnList = "project_id")
        }
)
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectMembership {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "project_id", nullable = false)
    private Project project;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false)
    private UserAccount user;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 24)
    private ProjectRole role;

    @Builder.Default
    @Column(nullable = false)
    private boolean active = true;

    @Column(nullable = false)
    private LocalDateTime joinedAt;

    private LocalDateTime removedAt;

    @PrePersist
    protected void onCreate() {
        if (joinedAt == null) {
            joinedAt = UtcDateTime.now();
        }
    }
}
