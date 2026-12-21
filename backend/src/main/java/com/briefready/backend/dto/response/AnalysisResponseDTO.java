package com.briefready.backend.dto.response;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnalysisResponseDTO {

    private String projectTitle;

    private String projectOverview;

    private List<RequirementAnalysisDTO> requirements;

    private List<AmbiguityDTO> ambiguities;

    private List<MissingDecisionDTO> missingDecisions;

    private List<ConflictDTO> conflicts;

    private List<SuggestedDeliverableDTO> suggestedDeliverables;

    private List<SuggestedRelationshipDTO> suggestedRelationships;
}
