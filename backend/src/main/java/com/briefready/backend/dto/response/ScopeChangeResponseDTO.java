package com.briefready.backend.dto.response;

import com.briefready.backend.enums.ScopeChangeReviewStatus;
import com.briefready.backend.enums.ScopeChangeType;
import com.briefready.backend.enums.ScopeImpact;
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

    private String title;

    private String description;

    private List<UUID> affectedRequirementIds;

    private ScopeImpact impact;

    private String originalText;

    private String proposedText;

    private String newClientRequest;

    private String reason;

    private ScopeChangeReviewStatus reviewStatus;

    private LocalDateTime createdAt;

    private LocalDateTime reviewedAt;
}
