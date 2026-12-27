package com.briefready.backend.dto.response;

import lombok.*;

import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ScopeDriftChangeDTO {

    private String tempId;

    private String title;

    private String changeType;

    private String description;

    private List<String> affectedRequirementIds;

    private String impact;

    private String reason;

    private Double confidence;

    private String aiSuggestedType;

    private List<EvidenceDTO> evidence;
}
