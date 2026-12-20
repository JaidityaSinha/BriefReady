package com.briefready.backend.dto.response;

import lombok.*;

import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GraphEdgeResponseDTO {

    private UUID id;

    private String source;

    private String target;

    private String relationType;

    private String reason;
}
