package com.briefready.backend.dto.response;

import lombok.*;

import java.util.List;
import java.util.UUID;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ProjectGraphResponseDTO {

    private UUID projectId;

    private List<GraphNodeResponseDTO> nodes;

    private List<GraphEdgeResponseDTO> edges;
}
