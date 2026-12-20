package com.briefready.backend.dto.response;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class EvidenceResponseDTO {

    private UUID id;

    private UUID projectId;

    private UUID requirementId;

    private String sourceText;

    private Integer startOffset;

    private Integer endOffset;

    private LocalDateTime createdAt;
}
