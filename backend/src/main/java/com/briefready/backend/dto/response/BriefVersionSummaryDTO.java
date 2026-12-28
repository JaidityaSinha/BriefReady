package com.briefready.backend.dto.response;

import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class BriefVersionSummaryDTO {

    private UUID id;

    private Integer versionNumber;

    private Integer majorVersion;

    private Integer minorVersion;

    private Integer patchVersion;

    private String versionLabel;

    private String changeSummary;

    private LocalDateTime createdAt;
}
