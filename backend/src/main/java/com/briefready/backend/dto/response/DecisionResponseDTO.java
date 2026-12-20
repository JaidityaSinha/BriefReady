package com.briefready.backend.dto.response;

import com.briefready.backend.enums.ApprovalStatus;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class DecisionResponseDTO {

    private UUID id;

    private UUID projectId;

    private UUID clarificationId;

    private String decisionText;

    private ApprovalStatus approvalStatus;

    private LocalDateTime createdAt;
}
