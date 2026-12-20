package com.briefready.backend.dto.response;

import com.briefready.backend.enums.ClarificationStatus;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ClarificationResponseDTO {

    private UUID id;

    private UUID projectId;

    private UUID requirementId;

    private String question;

    private String answer;

    private ClarificationStatus status;

    private String context;

    private LocalDateTime createdAt;
}
