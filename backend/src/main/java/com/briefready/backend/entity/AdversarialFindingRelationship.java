package com.briefready.backend.entity;

import jakarta.persistence.*;
import lombok.*;
import java.util.UUID;

@Entity @Table(name="adversarial_finding_relationships", uniqueConstraints=@UniqueConstraint(
        name="uk_adversarial_finding_relationship", columnNames={"source_finding_id", "target_finding_id"}))
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AdversarialFindingRelationship {
    @Id @GeneratedValue(strategy=GenerationType.UUID) private UUID id;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="source_finding_id", nullable=false)
    private AdversarialFinding sourceFinding;
    @ManyToOne(fetch=FetchType.LAZY, optional=false) @JoinColumn(name="target_finding_id", nullable=false)
    private AdversarialFinding targetFinding;
    @Column(nullable=false, length=16) private String relationshipType;
    @Column(length=500) private String reason;
}
