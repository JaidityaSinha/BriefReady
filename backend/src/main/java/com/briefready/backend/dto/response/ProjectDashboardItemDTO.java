package com.briefready.backend.dto.response;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectDashboardItemDTO {

    private UUID id;

    private String name;

    private LocalDateTime updatedAt;

    private long requirementCount;

    private long pendingApprovalCount;

    private long openClarificationCount;

    private long pendingScopeChangeCount;
}
