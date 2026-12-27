package com.briefready.backend.entity;

import com.briefready.backend.enums.AdversarialAnalystStatus;
import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name="adversarial_analyst_executions", uniqueConstraints=@UniqueConstraint(
        name="uk_adversarial_analyst_run", columnNames={"run_id", "analyst"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AdversarialAnalystExecution {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="run_id", nullable=false)
    private AdversarialRun run;
    @Column(nullable=false, length=24) private String analyst;
    @Enumerated(EnumType.STRING) @Column(nullable=false, length=16) private AdversarialAnalystStatus status;
    @Column(nullable=false) private Integer attempts;
    @Column(nullable=false, columnDefinition="TEXT") private String retryHistory;
    @Column(length=500) private String failureMessage;
    private LocalDateTime startedAt;
    private LocalDateTime completedAt;
    @PrePersist protected void onCreate() { if (attempts == null) attempts=0; if (retryHistory == null) retryHistory="[]"; if (status == null) status=AdversarialAnalystStatus.PENDING; }
}
