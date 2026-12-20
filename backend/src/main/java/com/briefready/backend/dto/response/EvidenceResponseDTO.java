package com.briefready.backend.dto.response;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;
import com.briefready.backend.enums.EvidenceLifecycleStatus;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EvidenceResponseDTO {

    private UUID id;

    private UUID projectId;

    private UUID requirementId;

    private UUID scopeChangeId;

    private EvidenceLifecycleStatus lifecycleStatus;

    private String sourceText;

    private Integer startOffset;

    private Integer endOffset;

    private LocalDateTime createdAt;
}
