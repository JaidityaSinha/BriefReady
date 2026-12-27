package com.briefready.backend.dto.response;

import com.briefready.backend.enums.ScopeChangeReviewStatus;
import com.briefready.backend.enums.ScopeChangeType;
import com.briefready.backend.enums.ScopeImpact;
import com.briefready.backend.enums.ScopeRemovalReviewStatus;
import com.briefready.backend.enums.ApprovalStatus;
import lombok.*;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScopeChangeResponseDTO {

    private UUID id;

    private UUID projectId;

    private ScopeChangeType changeType;

    private ScopeChangeType aiSuggestedType;

    private Double aiConfidence;

    private String title;

    private String description;

    private List<UUID> affectedRequirementIds;

    private List<UUID> aiAffectedRequirementIds;

    private ScopeImpact impact;

    private String originalText;

    private String proposedText;

    private String newClientRequest;

    private String reason;

    private ScopeChangeReviewStatus reviewStatus;

    private UUID resultingRequirementId;

    private ScopeRemovalReviewStatus removalReviewStatus;

    private ApprovalStatus requirementReviewStatus;

    private List<EvidenceResponseDTO> evidence;

    private LocalDateTime createdAt;

    private LocalDateTime reviewedAt;

    private LocalDateTime removalReviewedAt;

    private UUID classificationResolvedByUserId;

    private LocalDateTime classificationResolvedAt;
}
