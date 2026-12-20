package com.briefready.backend.dto.response;

import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SuggestedRelationshipDTO {

    private String sourceTempId;

    private String targetTempId;

    private String type;

    private String reason;
}
