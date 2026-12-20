package com.briefready.backend.dto.response;

import lombok.*;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class PersistedAnalysisResponseDTO {

    private UUID projectId;

    private AnalysisResponseDTO analysis;
}
