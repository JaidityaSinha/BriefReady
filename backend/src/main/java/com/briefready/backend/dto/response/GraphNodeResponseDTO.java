package com.briefready.backend.dto.response;

import lombok.*;

import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class GraphNodeResponseDTO {

    private String id;

    private String type;

    private String label;

    private Map<String, Object> data;
}
