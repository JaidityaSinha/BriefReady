package com.briefready.backend.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.*;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AnalysisRequest {

    @NotBlank(message = "Project request cannot be empty")
    @Size(max = 10000, message = "Project request cannot exceed 10000 characters")
    private String projectRequest;
}
