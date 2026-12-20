package com.briefready.backend.dto.response;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScopeDriftAnalysisResponseDTO {

    private UUID projectId;

    private List<ScopeChangeResponseDTO> changes;
}
