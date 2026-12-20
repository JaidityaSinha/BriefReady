package com.briefready.backend.dto.response;

import com.briefready.backend.enums.ApprovalStatus;
import com.briefready.backend.enums.RequirementStatus;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RequirementResponseDTO {

    private UUID id;

    private UUID projectId;

    private String title;

    private String description;

    private RequirementStatus status;

    private ApprovalStatus approvalStatus;

    private String sourceText;

    private String approvedTitle;

    private String approvedDescription;

    private boolean active;

    private LocalDateTime createdAt;
}
