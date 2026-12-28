package com.briefready.backend.dto.response;

import lombok.*;
import tools.jackson.databind.JsonNode;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BriefVersionResponseDTO {

    private UUID id;
    private UUID projectId;

    private Integer versionNumber;

    private Integer majorVersion;
    private Integer minorVersion;
    private Integer patchVersion;

    private String versionLabel;
    private JsonNode snapshot;
    private String changeSummary;
    private LocalDateTime createdAt;
}
