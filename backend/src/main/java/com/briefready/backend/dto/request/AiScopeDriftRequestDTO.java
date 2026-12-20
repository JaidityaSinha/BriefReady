package com.briefready.backend.dto.request;

import lombok.*;

import java.util.Map;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AiScopeDriftRequestDTO {

    private Map<String, Object> approvedBrief;

    private String newClientRequest;
}
