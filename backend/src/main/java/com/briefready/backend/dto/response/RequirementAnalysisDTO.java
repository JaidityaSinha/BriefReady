package com.briefready.backend.dto.response;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RequirementAnalysisDTO {

    private String tempId;

    private String title;

    private String description;

    private String classification;

    private List<EvidenceDTO> evidence;

    private Double confidence;
}
